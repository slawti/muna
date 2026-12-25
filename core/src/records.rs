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

// Parse once: validation, ordered projection and the borrowed rows all come from the same pass.
struct Edit<'de> {
    id: i64,
    replacement: Option<Record<'de>>,
    index: Option<usize>,
}

struct Scan<'a, 'de>(
    NaiveDate,
    Option<i64>,
    Option<&'a mut Vec<Record<'de>>>,
    i32,
    Option<&'a mut Edit<'de>>,
);

impl<'de> Visitor<'de> for Scan<'_, 'de> {
    type Value = Vec<i32>;

    fn expecting(&self, f: &mut fmt::Formatter) -> fmt::Result {
        f.write_str("a legacy record array")
    }

    fn visit_seq<A: SeqAccess<'de>>(mut self, mut records: A) -> Result<Self::Value, A::Error> {
        let mut projection = Projection::default();
        for index in 0..=MAX_RECORDS {
            let Some(mut record) = records.next_element::<Record>()? else {
                break;
            };
            if index == MAX_RECORDS {
                return Err(A::Error::custom("too many records"));
            }
            let output = self.2.as_ref().map_or(index, |rows| rows.len() as i32);
            if let Some(edit) = self.4.as_mut().filter(|e| record.id == Some(e.id)) {
                if edit.index.replace(output as usize).is_some() {
                    return Err(A::Error::custom("duplicate edit ID"));
                }
                // Validate even the row being removed. Never repair malformed input by deleting it.
                Projection::default()
                    .push(&record, index, self.0, self.1)
                    .ok_or_else(|| A::Error::custom("invalid original record"))?;
                let Some(row) = edit.replacement.take() else {
                    continue;
                };
                if record.name.is_some() != row.name.is_some() {
                    return Err(A::Error::custom("changed record kind"));
                }
                record = row;
            }
            projection
                .push(&record, output, self.0, self.1)
                .ok_or_else(|| A::Error::custom("invalid record"))?;
            if let Some(rows) = self.2.as_mut() {
                rows.push(record);
            }
        }
        if let Some(edit) = self.4.filter(|e| e.id == -1) {
            let rows = self.2.ok_or_else(|| A::Error::custom("missing rows"))?;
            let row = edit
                .replacement
                .take()
                .ok_or_else(|| A::Error::custom("missing draft"))?;
            let next = self
                .1
                .and_then(|id| id.checked_add(1))
                .ok_or_else(|| A::Error::custom("ID exhausted"))?;
            projection
                .push(&row, rows.len() as i32, self.0, Some(next))
                .ok_or_else(|| A::Error::custom("invalid addition"))?;
            edit.index = Some(rows.len());
            rows.push(row);
        }
        Ok(projection.finish(self.3))
    }
}

#[derive(Default)]
struct Projection {
    contacts: Vec<i32>,
    home: Vec<(i32, i32, i32)>,
    ids: std::collections::HashSet<i64>,
}

impl Projection {
    fn push(
        &mut self,
        record: &Record,
        index: i32,
        today: NaiveDate,
        next_id: Option<i64>,
    ) -> Option<()> {
        match (next_id, record.id) {
            (None, None) => (),
            (Some(next), Some(id)) if id > 0 && id < next && self.ids.insert(id) => (),
            _ => return None,
        }
        // The Android editors use String.trim(), which strips chars through U+0020.
        let label = record.name.as_ref().or(record.title.as_ref())?;
        if index == MAX_RECORDS || !label.bytes().any(|b| b > b' ') {
            return None;
        }
        match (
            &record.name,
            &record.title,
            &record.date,
            &record.time,
            &record.birthday,
        ) {
            (Some(_), None, None, None, birthday) => {
                self.contacts.push(index);
                if let Some(Some(text)) = birthday {
                    let birthday = date(text)?.with_year(2000)?;
                    let days = crate::birthday_days_until(
                        today.year(),
                        today.ordinal() as i32,
                        birthday.ordinal() as i32,
                    );
                    self.home.push((!index, days, 1440));
                }
            }
            (None, Some(_), Some(text), time, None) => {
                if next_id.is_none() && (time.is_some() || record.notes.is_some()) {
                    return None;
                }
                let at = match time {
                    Some(t) => minute(t)?,
                    None => 1440,
                };
                let event = date(text)?;
                let days = crate::days_until(today.to_epoch_days(), event.to_epoch_days());
                self.home.push((index, i32::try_from(days).ok()?, at));
            }
            _ => return None,
        }
        Some(())
    }

    fn finish(self, now: i32) -> Vec<i32> {
        let Self {
            contacts, mut home, ..
        } = self;
        let past = |days, at| days < 0 || (days == 0 && at <= now);
        home.sort_by_key(|&(_, days, at)| {
            if past(days, at) {
                (true, -days, -at)
            } else {
                (false, days, at)
            }
        });
        let mut result = Vec::with_capacity(1 + contacts.len() + 2 * home.len());
        result.push(contacts.len() as i32);
        result.extend(contacts);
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
        result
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
        .deserialize_seq(Scan(
            NaiveDate::from_epoch_days(today)?,
            next,
            None,
            now,
            None,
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
    pub table: Vec<u8>,
    pub index: i32,
    pub id: i64,
}

fn put_text(out: &mut Vec<u8>, text: Option<&str>) {
    match text {
        Some(value) => {
            out.extend_from_slice(&(value.len() as i32).to_be_bytes());
            out.extend_from_slice(value.as_bytes());
        }
        None => out.extend_from_slice(&(-1i32).to_be_bytes()),
    }
}

/// One blob for Java: projection, then record count, then ID and six nullable texts per row.
fn blob(projection: &[i32], rows: &[Record]) -> Vec<u8> {
    let mut out = Vec::new();
    out.extend_from_slice(&(projection.len() as i32).to_be_bytes());
    for value in projection {
        out.extend_from_slice(&value.to_be_bytes());
    }
    out.extend_from_slice(&(rows.len() as i32).to_be_bytes());
    for row in rows {
        out.extend_from_slice(&row.id.unwrap_or(0).to_be_bytes());
        for text in [
            row.title.as_deref(),
            row.name.as_deref(),
            row.date.as_deref(),
            row.time.as_deref(),
            row.notes.as_deref(),
        ] {
            put_text(&mut out, text);
        }
        put_text(
            &mut out,
            row.birthday.as_ref().and_then(|value| value.as_deref()),
        );
    }
    out
}

/// Validated version 2 input only. Java decodes the blob without building a JSON tree.
pub fn view_at(json: &[u8], today: i32, now: i32) -> Option<Vec<u8>> {
    if json.len() > MAX_BYTES || !(0..1440).contains(&now) {
        return None;
    }
    let vault: Vault = serde_json::from_slice(json).ok()?;
    if vault.version != 2 || vault.next_id < 1 {
        return None;
    }
    let mut rows = Vec::new();
    let mut input = serde_json::Deserializer::from_str(vault.records.get());
    let projection = input
        .deserialize_seq(Scan(
            NaiveDate::from_epoch_days(today)?,
            Some(vault.next_id),
            Some(&mut rows),
            now,
            None,
        ))
        .ok()?;
    input.end().ok()?;
    Some(blob(&projection, &rows))
}

/// A draft has no ID. -1 adds it; a missing draft deletes an existing ID.
pub fn edit_at(json: &[u8], id: i64, draft: Option<&[u8]>, today: i32, now: i32) -> Option<Change> {
    if json.len() > MAX_BYTES
        || draft.is_some_and(|b| b.len() > MAX_BYTES)
        || !(0..1440).contains(&now)
    {
        return None;
    }
    let vault: Vault = serde_json::from_slice(json).ok()?;
    if vault.version != 2 || vault.next_id < 1 {
        return None;
    }
    let next = vault.next_id;
    let mut rows = Vec::new();
    let day = NaiveDate::from_epoch_days(today)?;
    let mut input = serde_json::Deserializer::from_str(vault.records.get());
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
    let mut edit = Edit {
        id,
        replacement,
        index: None,
    };
    let projection = input
        .deserialize_seq(Scan(day, Some(next), Some(&mut rows), now, Some(&mut edit)))
        .ok()?;
    input.end().ok()?;
    let index = edit.index?;
    let data = encode(&rows, next.checked_add(i64::from(id == -1))?)?;
    // The projection addresses the entire new document. Only the changed row crosses JNI.
    let changed = if draft.is_some() {
        &rows[index..=index]
    } else {
        &[]
    };
    let table = blob(&projection, changed);
    Some(Change {
        data,
        table,
        index: index as i32,
        id: assigned,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn edit(json: &[u8], id: i64, draft: Option<&[u8]>, today: i32) -> Option<Change> {
        let change = edit_at(json, id, draft, today, 0)?;
        let full = view_at(&change.data, today, 0).unwrap();
        assert_eq!(projection(&change.table), projection(&full));
        let at = 4 + 4 * projection(&change.table).len();
        let count = &change.table[at..at + 4];
        if draft.is_some() {
            assert_eq!(count, 1i32.to_be_bytes());
            assert_eq!(&change.table[at + 4..at + 12], change.id.to_be_bytes());
        } else {
            assert_eq!(count, 0i32.to_be_bytes());
            assert_eq!(change.table.len(), at + 4);
        }
        Some(change)
    }

    // The blob starts with the projection length and its values.
    fn projection(view: &[u8]) -> Vec<i32> {
        let len = i32::from_be_bytes(view[0..4].try_into().unwrap()) as usize;
        (0..len)
            .map(|i| i32::from_be_bytes(view[4 + i * 4..8 + i * 4].try_into().unwrap()))
            .collect()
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
        assert_eq!(projection(&changed.table), [0, 0, 0, 1, 0, 2, -1]);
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
        assert_eq!(projection(&changed.table), [2, 0, 1, !1, 0]);
        let doc: serde_json::Value = serde_json::from_slice(&changed.data).unwrap();
        assert_eq!(doc["records"][0]["notes"], "x\ny");
        assert!(doc["records"][0].get("birthday").unwrap().is_null());
        let removed = edit(&changed.data, 2, None, 0).unwrap();
        let date = br#"{"title":"Today","date":"1970-01-01"}"#;
        let added = edit(&removed.data, -1, Some(date), 0).unwrap();
        assert_eq!((added.id, added.index), (3, 1));
        assert_eq!(projection(&added.table), [1, 0, 1, 0]);
        assert!(edit(&added.data, 2, None, 0).is_none());
        assert!(edit(&added.data, 1, Some(date), 0).is_none());
    }

    #[test]
    fn edits_cannot_hide_bad_source_rows() {
        for data in [
            r#"{"version":2,"nextId":2,"records":[{"id":1,"name":" "}]}"#,
            r#"{"version":2,"nextId":2,"records":[{"id":1,"name":"A"},{"id":1,"name":"B"}]}"#,
            r#"{"version":2,"nextId":1,"records":[{"id":1,"name":"A"}]}"#,
        ] {
            assert!(edit(data.as_bytes(), 1, None, 0).is_none());
            assert!(edit(data.as_bytes(), 1, Some(br#"{"name":"OK"}"#), 0).is_none());
            assert!(edit(data.as_bytes(), -1, Some(br#"{"name":"OK"}"#), 0).is_none());
        }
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
    fn view_blob_carries_projection_and_display_text() {
        let data = br#"{"version":2,"nextId":4,"records":[{"id":1,"title":"A","date":"1970-01-01","time":"14:00"},{"id":2,"name":"Ada","birthday":"2000-02-29","notes":"tea"},{"id":3,"title":"B","date":"1969-12-31"}]}"#;
        let view = view_at(data, 0, 540).unwrap();
        let expected = project_at(data, 0, 540).unwrap();
        let len = i32::from_be_bytes(view[0..4].try_into().unwrap()) as usize;
        assert_eq!(len, expected.len());
        for (i, value) in expected.iter().enumerate() {
            let start = 4 + i * 4;
            assert_eq!(
                i32::from_be_bytes(view[start..start + 4].try_into().unwrap()),
                *value
            );
        }
        let mut at = 4 + len * 4;
        let count = i32::from_be_bytes(view[at..at + 4].try_into().unwrap());
        at += 4;
        assert_eq!(count, 3);
        let mut texts = Vec::new();
        for _ in 0..count {
            at += 8; // ID
            for _ in 0..6 {
                let len = i32::from_be_bytes(view[at..at + 4].try_into().unwrap());
                at += 4;
                texts.push(if len < 0 {
                    None
                } else {
                    let text = std::str::from_utf8(&view[at..at + len as usize]).unwrap();
                    at += len as usize;
                    Some(text.to_string())
                });
            }
        }
        assert_eq!(at, view.len());
        assert_eq!(texts[0].as_deref(), Some("A"));
        assert_eq!(texts[7].as_deref(), Some("Ada"));
        assert_eq!(texts[10].as_deref(), Some("tea"));
        assert_eq!(texts[11].as_deref(), Some("2000-02-29"));
        assert!(view_at(
            br#"{"version":2,"nextId":1,"records":[{"name":"A"}]}"#,
            0,
            0
        )
        .is_none());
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
