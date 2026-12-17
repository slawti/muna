use chrono::{Datelike, NaiveDate};
use serde::de::{Error, SeqAccess, Visitor};
use serde::{Deserialize, Deserializer};
use std::{borrow::Cow, fmt};

const LEGACY_BYTES: usize = 16 * 1024 * 1024;
pub(crate) const MAX_BYTES: usize = 20 * 1024 * 1024;
const MAX_RECORDS: i32 = 100_000;

#[derive(Default, serde::Serialize)]
struct Record<'a> {
    #[serde(skip_serializing_if = "Option::is_none")]
    id: Option<i64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    name: Option<Cow<'a, str>>,
    #[serde(skip_serializing_if = "Option::is_none")]
    title: Option<Cow<'a, str>>,
    #[serde(skip_serializing_if = "Option::is_none")]
    date: Option<Cow<'a, str>>,
    #[serde(skip_serializing_if = "Option::is_none")]
    time: Option<Cow<'a, str>>,
    #[serde(skip_serializing_if = "Option::is_none")]
    notes: Option<Cow<'a, str>>,
    #[serde(skip_serializing_if = "Option::is_none")]
    birthday: Option<Option<Cow<'a, str>>>,
}

#[derive(Deserialize)]
struct Text<'a>(#[serde(borrow)] Cow<'a, str>);

struct Object;
impl<'de> Visitor<'de> for Object {
    type Value = Record<'de>;

    fn expecting(&self, f: &mut fmt::Formatter) -> fmt::Result {
        f.write_str("a record object")
    }

    fn visit_map<M: serde::de::MapAccess<'de>>(self, mut map: M) -> Result<Self::Value, M::Error> {
        let mut record = Record::default();
        while let Some(Text(key)) = map.next_key()? {
            let slot = match key.as_ref() {
                "id" if record.id.is_none() => {
                    record.id = Some(map.next_value()?);
                    continue;
                }
                "name" => &mut record.name,
                "title" => &mut record.title,
                "date" => &mut record.date,
                "time" => &mut record.time,
                "notes" => &mut record.notes,
                "birthday" if record.birthday.is_none() => {
                    record.birthday = Some(map.next_value::<Option<Text>>()?.map(|v| v.0));
                    continue;
                }
                _ => return Err(M::Error::custom("invalid field")),
            };
            if slot.is_some() {
                return Err(M::Error::custom("duplicate field"));
            }
            *slot = Some(map.next_value::<Text>()?.0);
        }
        Ok(record)
    }
}

impl<'de> Deserialize<'de> for Record<'de> {
    fn deserialize<D: Deserializer<'de>>(input: D) -> Result<Self, D::Error> {
        input.deserialize_map(Object)
    }
}

fn date(text: &str) -> Option<NaiveDate> {
    let value = text.parse::<NaiveDate>().ok()?;
    // Chrono also accepts unpadded dates that LocalDate.parse rejects.
    (value.to_string() == text).then_some(value)
}

fn minute(text: &str) -> Option<i32> {
    let [a, b, b':', c, d] = *text.as_bytes() else {
        return None;
    };
    if ![a, b, c, d].iter().all(u8::is_ascii_digit) {
        return None;
    }
    let hour = (a - b'0') * 10 + b - b'0';
    let min = (c - b'0') * 10 + d - b'0';
    (hour < 24 && min < 60).then_some(i32::from(hour) * 60 + i32::from(min))
}

struct Projection<'a, 'de>(
    NaiveDate,
    Option<i64>,
    Option<&'a mut Vec<Record<'de>>>,
    i32,
);

impl<'de> Visitor<'de> for Projection<'_, 'de> {
    type Value = Vec<i32>;

    fn expecting(&self, f: &mut fmt::Formatter) -> fmt::Result {
        f.write_str("a legacy record array")
    }

    fn visit_seq<A: SeqAccess<'de>>(mut self, mut records: A) -> Result<Self::Value, A::Error> {
        let today = self.0;
        let mut result = vec![0];
        let mut home = Vec::new();
        let mut ids = std::collections::HashSet::new();
        let invalid = || A::Error::custom("invalid record");
        for index in 0..=MAX_RECORDS {
            let Some(record) = records.next_element::<Record>()? else {
                break;
            };
            match (self.1, record.id) {
                (None, None) => (),
                (Some(next), Some(id)) if id > 0 && id < next && ids.insert(id) => (),
                _ => return Err(invalid()),
            }
            // The Android editors use String.trim(), which strips chars through U+0020.
            let label = record
                .name
                .as_ref()
                .or(record.title.as_ref())
                .ok_or_else(invalid)?;
            if index == MAX_RECORDS || !label.bytes().any(|b| b > b' ') {
                return Err(invalid());
            }
            match (
                &record.name,
                &record.title,
                &record.date,
                &record.time,
                &record.birthday,
            ) {
                (Some(_), None, None, None, birthday) => {
                    if self.2.is_none() {
                        result.push(index);
                    }
                    if let Some(Some(text)) = birthday {
                        let birthday = date(text)
                            .and_then(|d| d.with_year(2000))
                            .ok_or_else(invalid)?;
                        if self.2.is_none() {
                            let days = crate::birthday_days_until(
                                today.year(),
                                today.ordinal() as i32,
                                birthday.ordinal() as i32,
                            );
                            home.push((!index, days, 1440));
                        }
                    }
                }
                (None, Some(_), Some(text), time, None) => {
                    if self.1.is_none() && (time.is_some() || record.notes.is_some()) {
                        return Err(invalid());
                    }
                    let at = match time {
                        Some(t) => minute(t).ok_or_else(invalid)?,
                        None => 1440,
                    };
                    let event = date(text).ok_or_else(invalid)?;
                    if self.2.is_none() {
                        let days = crate::days_until(today.to_epoch_days(), event.to_epoch_days());
                        home.push((index, i32::try_from(days).map_err(|_| invalid())?, at));
                    }
                }
                _ => return Err(invalid()),
            }
            if let Some(rows) = self.2.as_mut() {
                rows.push(record);
            }
        }
        result[0] = result.len() as i32 - 1;
        let past = |days, at| days < 0 || (days == 0 && at <= self.3);
        home.sort_by_key(|&(_, days, at)| {
            if past(days, at) {
                (true, -days, -at)
            } else {
                (false, days, at)
            }
        });
        // Negative days mark Past, including elapsed times on the current day.
        result.extend(home.into_iter().flat_map(|(index, days, at)| {
            [
                index,
                if days == 0 && past(days, at) {
                    -1
                } else {
                    days
                },
            ]
        }));
        Ok(result)
    }
}

#[derive(Deserialize)]
#[serde(deny_unknown_fields, rename_all = "camelCase")]
struct Vault<'a> {
    version: u32,
    next_id: i64,
    #[serde(borrow)]
    records: &'a serde_json::value::RawValue,
}

fn legacy(json: &[u8]) -> bool {
    json.iter().find(|b| !b.is_ascii_whitespace()) == Some(&b'[')
}

/// Contact count and indices, then Home pairs of (date index or !contact index, days).
pub fn project(json: &[u8], today: i32) -> Option<Vec<i32>> {
    project_at(json, today, 0)
}

pub fn project_at(json: &[u8], today: i32, now: i32) -> Option<Vec<i32>> {
    if json.len() > MAX_BYTES || !(0..1440).contains(&now) {
        return None;
    }
    let (array, next) = if legacy(json) {
        if json.len() > LEGACY_BYTES {
            return None;
        }
        (json, None)
    } else {
        let vault: Vault = serde_json::from_slice(json).ok()?;
        if vault.version != 2 || vault.next_id < 1 {
            return None;
        }
        (vault.records.get().as_bytes(), Some(vault.next_id))
    };
    let mut input = serde_json::Deserializer::from_slice(array);
    let result = input
        .deserialize_seq(Projection(
            NaiveDate::from_epoch_days(today)?,
            next,
            None,
            now,
        ))
        .ok()?;
    input.end().ok()?;
    Some(result)
}

pub fn migrate(json: &[u8], today: i32) -> Option<Vec<u8>> {
    let before = project(json, today)?;
    if !legacy(json) {
        return Some(json.to_vec());
    }
    let mut records: Vec<serde_json::Value> = serde_json::from_slice(json).ok()?;
    for (index, record) in records.iter_mut().enumerate() {
        record["id"] = (index + 1).into();
    }
    let data = encode(&records, records.len() as i64 + 1)?;
    (project(&data, today)? == before).then_some(data)
}

fn encode(records: &[impl serde::Serialize], next: i64) -> Option<Vec<u8>> {
    let mut data = format!(r#"{{"version":2,"nextId":{next},"records":"#).into_bytes();
    serde_json::to_writer(&mut data, records).ok()?;
    data.push(b'}');
    (data.len() <= MAX_BYTES).then_some(data)
}

pub struct Change {
    pub data: Vec<u8>,
    pub projection: Vec<i32>,
    pub index: i32,
    pub id: i64,
}

/// A draft has no ID. -1 adds it; a missing draft deletes an existing ID.
pub fn edit_at(json: &[u8], id: i64, draft: Option<&[u8]>, today: i32, now: i32) -> Option<Change> {
    if json.len() > MAX_BYTES || draft.is_some_and(|b| b.len() > MAX_BYTES) {
        return None;
    }
    let vault: Vault = serde_json::from_slice(json).ok()?;
    if vault.version != 2 || vault.next_id < 1 {
        return None;
    }
    let mut next = vault.next_id;
    let mut rows = Vec::new();
    // Validate even the row being removed. Never repair malformed input by deleting it.
    let mut input = serde_json::Deserializer::from_str(vault.records.get());
    input
        .deserialize_seq(Projection(
            NaiveDate::from_epoch_days(today)?,
            Some(next),
            Some(&mut rows),
            now,
        ))
        .ok()?;
    let assigned = if id == -1 { next } else { id };
    let replacement = match draft {
        Some(bytes) => {
            let mut row: Record = serde_json::from_slice(bytes).ok()?;
            if row.id.is_some() {
                return None;
            }
            row.id = Some(assigned);
            Some(row)
        }
        None => None,
    };
    let index;
    if id == -1 {
        index = rows.len();
        if index >= MAX_RECORDS as usize {
            return None;
        }
        next = next.checked_add(1)?;
        rows.push(replacement?);
    } else {
        index = rows.iter().position(|row| row.id == Some(id))?;
        if let Some(row) = replacement {
            if rows[index].name.is_some() != row.name.is_some() {
                return None;
            }
            rows[index] = row;
        } else {
            rows.remove(index);
        }
    }
    let data = encode(&rows, next)?;
    let projection = project_at(&data, today, now)?;
    Some(Change {
        data,
        projection,
        index: index as i32,
        id: assigned,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn edit(json: &[u8], id: i64, draft: Option<&[u8]>, today: i32) -> Option<Change> {
        edit_at(json, id, draft, today, 0)
    }

    #[test]
    fn local_minute_boundaries_and_private_notes() {
        let data = br#"{"version":2,"nextId":4,"records":[{"id":1,"title":"A","date":"1970-01-01"},{"id":2,"title":"B","date":"1970-01-01","time":"14:00"},{"id":3,"title":"C","date":"1970-01-01","time":"09:00","notes":"private"}]}"#;
        assert_eq!(project_at(data, 0, 539).unwrap(), [0, 2, 0, 1, 0, 0, 0]);
        assert_eq!(project_at(data, 0, 540).unwrap(), [0, 1, 0, 0, 0, 2, -1]);
        assert_eq!(project_at(data, 0, 1439).unwrap(), [0, 0, 0, 1, -1, 2, -1]);
        assert_eq!(project_at(data, 1, 0).unwrap(), [0, 0, -1, 1, -1, 2, -1]);
        let changed = edit_at(
            data,
            2,
            Some(br#"{"title":"B","date":"1970-01-01"}"#),
            0,
            840,
        )
        .unwrap();
        assert_eq!(changed.projection, [0, 0, 0, 1, 0, 2, -1]);
        assert!(std::str::from_utf8(&changed.data)
            .unwrap()
            .contains("private"));
        for bad in ["24:00", "9:00", "09:60", "00:00:00", "-1:30"] {
            assert!(minute(bad).is_none());
        }
        assert!(edit(data, -1, Some(br#"{"name":"A","time":"09:00"}"#), 0).is_none());
    }

    #[test]
    fn edits_follow_ids_and_preserve_other_fields() {
        let input = migrate(
            br#"[{"name":"A","birthday":null,"notes":"x\ny"},{"name":"A"}]"#,
            0,
        )
        .unwrap();
        let changed = edit(
            &input,
            2,
            Some(br#"{"name":"B","birthday":"2000-01-01"}"#),
            0,
        )
        .unwrap();
        assert_eq!((changed.index, changed.id), (1, 2));
        assert_eq!(changed.projection, [2, 0, 1, !1, 0]);
        let doc: serde_json::Value = serde_json::from_slice(&changed.data).unwrap();
        assert_eq!(doc["records"][0]["notes"], "x\ny");
        assert!(doc["records"][0].get("birthday").unwrap().is_null());
        let removed = edit(&changed.data, 2, None, 0).unwrap();
        let date = br#"{"title":"Today","date":"1970-01-01"}"#;
        let added = edit(&removed.data, -1, Some(date), 0).unwrap();
        assert_eq!((added.id, added.index), (3, 1));
        assert_eq!(added.projection, [1, 0, 1, 0]);
        assert!(edit(&added.data, 2, None, 0).is_none());
        assert!(edit(&added.data, 1, Some(date), 0).is_none());
    }

    #[test]
    fn rejects_invalid_edits_and_exhausted_ids() {
        let input = migrate(b"[]", 0).unwrap();
        for draft in [
            r#"{"name":"A","id":1}"#,
            r#"{"name":" "}"#,
            r#"{"name":"A","name":"B"}"#,
        ] {
            assert!(edit(&input, -1, Some(draft.as_bytes()), 0).is_none());
        }
        let full = br#"{"version":2,"nextId":9223372036854775807,"records":[]}"#;
        assert!(edit(full, -1, Some(br#"{"name":"A"}"#), 0).is_none());
        assert!(edit(&input, -1, None, 0).is_none());
    }

    #[test]
    fn migration_preserves_fields_and_is_repeatable() {
        let input = br#"[{"name":"A","notes":"\u2603\n","birthday":"2000-02-29"},{"name":"A","notes":"\u2603\n","birthday":"2000-02-29"},{"title":"D","date":"2001-01-01"}]"#;
        let data = migrate(input, 0).unwrap();
        assert_eq!(migrate(input, 0).unwrap(), data);
        assert_eq!(migrate(&data, 1).unwrap(), data);
        let mut doc: serde_json::Value = serde_json::from_slice(&data).unwrap();
        assert_eq!(doc["nextId"], 4);
        let rows = doc["records"].as_array_mut().unwrap();
        for (i, row) in rows.iter_mut().enumerate() {
            assert_eq!(row.as_object_mut().unwrap().remove("id").unwrap(), i + 1);
        }
        let original: serde_json::Value = serde_json::from_slice(input).unwrap();
        assert_eq!(doc["records"], original);
    }

    #[test]
    fn rejects_invalid_versions_and_ids() {
        for bad in [
            r#"[{"name":"A","id":1}]"#,
            r#"{"version":3,"nextId":1,"records":[]}"#,
            r#"{"version":2,"nextId":0,"records":[]}"#,
            r#"{"version":2,"nextId":2,"records":[{"name":"A"}]}"#,
            r#"{"version":2,"nextId":2,"records":[{"name":"A","id":0}]}"#,
            r#"{"version":2,"nextId":2,"records":[{"name":"A","id":2}]}"#,
            r#"{"version":2,"nextId":2,"records":[{"name":"A","id":1},{"name":"B","id":1}]}"#,
        ] {
            assert!(migrate(bad.as_bytes(), 0).is_none());
        }
    }

    #[test]
    fn keeps_contacts_and_stably_orders_both_home_sections() {
        let json = br#"[
            {"name":"A","birthday":"2000-01-02","notes":"private\ntext"},
            {"title":"Past","date":"1969-12-30"},
            {"name":"A"},
            {"title":"Past","date":"1969-12-31"},
            {"title":"Next","date":"1970-01-02"},
            {"title":"Now","date":"1970-01-01"},
            {"name":"B","birthday":null},
            {"title":"Past","date":"1969-12-31"}
        ]"#;
        assert_eq!(
            project(json, 0),
            Some(vec![3, 0, 2, 6, 5, 0, !0, 1, 4, 1, 3, -1, 7, -1, 1, -2])
        );
    }

    #[test]
    fn maps_leap_birthday_to_february_28_in_1970() {
        let json = br#"[{"name":"\u2603","birthday":"2000-02-29"}]"#;
        assert_eq!(project(json, 58), Some(vec![1, 0, !0, 0]));
    }

    #[test]
    fn rejects_whole_input_on_invalid_record() {
        for bad in [
            "[",
            "{}",
            "[] true",
            "[null]",
            "[[\"A\"]]",
            r#"[{"name":"A"},{"name":" "}]"#,
            r#"[{"title":"","date":"1970-01-01"}]"#,
            r#"[{"name":"A","name":"B"}]"#,
            r#"[{"name":"A","unknown":true}]"#,
            r#"[{"name":"A","notes":null}]"#,
            r#"[{"name":"A","date":null}]"#,
            r#"[{"title":"A","date":"1970-01-01","birthday":null}]"#,
            r#"[{"name":"A","birthday":123}]"#,
            r#"[{"name":"A","birthday":"2001-02-29"}]"#,
            r#"[{"title":"B","date":"1970-1-01"}]"#,
            r#"[{"title":"B"}]"#,
        ] {
            assert_eq!(project(bad.as_bytes(), 0), None, "{bad}");
        }
        assert_eq!(project(b"[]", i32::MAX), None);
    }

    #[test]
    fn enforces_inclusive_limits() {
        let mut bytes = vec![b' '; LEGACY_BYTES];
        bytes[..2].copy_from_slice(b"[]");
        assert_eq!(project(&bytes, 0), Some(vec![0]));
        bytes.push(b' ');
        assert_eq!(project(&bytes, 0), None);

        let mut json = format!(
            "[{}]",
            vec![r#"{"name":"A"}"#; MAX_RECORDS as usize].join(",")
        );
        assert_eq!(project(json.as_bytes(), 0).unwrap()[0], MAX_RECORDS);
        json.insert_str(1, r#"{"name":"A"},"#);
        assert_eq!(project(json.as_bytes(), 0), None);
    }
}
