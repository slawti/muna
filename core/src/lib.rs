pub mod backup;
pub mod records;

use jni::objects::{JByteArray, JClass, JValue};
use jni::JNIEnv;
use zeroize::Zeroizing;

fn read_bytes(env: &JNIEnv, input: &JByteArray) -> Option<Zeroizing<Vec<u8>>> {
    if input.is_null() || env.get_array_length(input).ok()? as usize > records::MAX_BYTES {
        return None;
    }
    Some(Zeroizing::new(env.convert_byte_array(input).ok()?))
}

#[no_mangle]
pub extern "system" fn Java_app_muna_Rules_editTimed(
    mut env: JNIEnv,
    _class: JClass,
    input: JByteArray,
    id: i64,
    draft: JByteArray,
    today: i32,
    minute: i32,
    timing: jni::objects::JLongArray,
) -> jni::sys::jobject {
    std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let bytes = read_bytes(&env, &input)?;
        let draft = if draft.is_null() {
            None
        } else {
            Some(read_bytes(&env, &draft)?)
        };
        let start = (!timing.is_null()).then(std::time::Instant::now);
        let change = records::edit_at(
            &bytes,
            id,
            draft.as_ref().map(|b| b.as_slice()),
            today,
            minute,
        )?;
        if let Some(start) = start {
            env.set_long_array_region(&timing, 0, &[start.elapsed().as_nanos() as i64])
                .ok()?;
        }
        let data = Zeroizing::new(change.data);
        let output = env.byte_array_from_slice(&data).ok()?;
        let table = env.byte_array_from_slice(&change.table).ok()?;
        let result = env
            .new_object(
                "app/muna/Rules$Change",
                "([B[BIJ)V",
                &[
                    JValue::Object(&output),
                    JValue::Object(&table),
                    JValue::Int(change.index),
                    JValue::Long(change.id),
                ],
            )
            .ok()?;
        Some(result.into_raw())
    }))
    .ok()
    .flatten()
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_app_muna_Rules_migrate(
    env: JNIEnv,
    _class: JClass,
    input: JByteArray,
    today: i32,
) -> jni::sys::jbyteArray {
    std::panic::catch_unwind(|| {
        let bytes = read_bytes(&env, &input)?;
        let data = Zeroizing::new(records::migrate(&bytes, today)?);
        Some(env.byte_array_from_slice(&data).ok()?.into_raw())
    })
    .ok()
    .flatten()
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_app_muna_Rules_view(
    env: JNIEnv,
    _class: JClass,
    input: JByteArray,
    today: i32,
    minute: i32,
) -> jni::sys::jbyteArray {
    std::panic::catch_unwind(|| {
        let bytes = read_bytes(&env, &input)?;
        let view = Zeroizing::new(records::view_at(&bytes, today, minute)?);
        Some(env.byte_array_from_slice(&view).ok()?.into_raw())
    })
    .ok()
    .flatten()
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_app_muna_Backup_seal(
    env: JNIEnv,
    _class: JClass,
    document: JByteArray,
    password: JByteArray,
) -> jni::sys::jbyteArray {
    std::panic::catch_unwind(|| {
        let data = read_bytes(&env, &document)?;
        let password = read_bytes(&env, &password)?;
        let sealed = Zeroizing::new(backup::seal(&data, &password)?);
        Some(env.byte_array_from_slice(&sealed).ok()?.into_raw())
    })
    .ok()
    .flatten()
    .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_app_muna_Backup_open(
    env: JNIEnv,
    _class: JClass,
    file: JByteArray,
    password: JByteArray,
) -> jni::sys::jbyteArray {
    std::panic::catch_unwind(|| {
        if file.is_null() || env.get_array_length(&file).ok()? as usize > backup::MAX_FILE {
            return None;
        }
        let bytes = Zeroizing::new(env.convert_byte_array(file).ok()?);
        let password = read_bytes(&env, &password)?;
        let data = Zeroizing::new(backup::open(&bytes, &password)?);
        Some(env.byte_array_from_slice(&data).ok()?.into_raw())
    })
    .ok()
    .flatten()
    .unwrap_or(std::ptr::null_mut())
}

/// Inputs are local calendar epoch days, never timestamps divided by 24 hours.
pub fn days_until(today: i32, event: i32) -> i64 {
    i64::from(event) - i64::from(today)
}

#[cfg(feature = "host-bench")]
#[no_mangle]
pub extern "system" fn Java_app_muna_Benchmark_daysUntil(
    _env: *mut core::ffi::c_void,
    _class: *mut core::ffi::c_void,
    today: i32,
    event: i32,
) -> i64 {
    days_until(today, event)
}

fn is_leap_year(year: i64) -> bool {
    year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
}

/// Birthday is a one-based day of year in a leap year. Today uses its actual year.
pub fn birthday_days_until(today_year: i32, today_day: i32, leap_birthday_day: i32) -> i32 {
    const FEB_29: i32 = 60;
    let year = i64::from(today_year);
    let birthday_in =
        |year| leap_birthday_day - i32::from(leap_birthday_day >= FEB_29 && !is_leap_year(year));
    let remaining = birthday_in(year) - today_day;
    if remaining >= 0 {
        remaining
    } else {
        365 + i32::from(is_leap_year(year)) - today_day + birthday_in(year + 1)
    }
}

#[cfg(feature = "host-bench")]
#[no_mangle]
pub extern "system" fn Java_app_muna_Benchmark_birthdayDaysUntil(
    _env: *mut core::ffi::c_void,
    _class: *mut core::ffi::c_void,
    today_year: i32,
    today_day: i32,
    leap_birthday_day: i32,
) -> i32 {
    birthday_days_until(today_year, today_day, leap_birthday_day)
}

/// Use the persisted count of distinct completions, not today's date.
pub fn next_split_day(completed: u64, split_length: u32) -> Option<u32> {
    completed
        .checked_rem(u64::from(split_length))
        .map(|day| day as u32)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn one_time_date_crosses_from_upcoming_to_past() {
        assert_eq!(days_until(20000, 20001), 1);
        assert_eq!(days_until(20001, 20001), 0);
        assert_eq!(days_until(20002, 20001), -1);
    }

    #[test]
    fn birthday_recurs_across_new_year() {
        assert_eq!(birthday_days_until(2023, 365, 1), 1);
        assert_eq!(birthday_days_until(2024, 1, 1), 0);
        assert_eq!(birthday_days_until(2024, 2, 1), 365);
    }

    #[test]
    fn february_29_birthday_uses_february_28_in_non_leap_years() {
        assert_eq!(birthday_days_until(2023, 59, 60), 0);
        assert_eq!(birthday_days_until(2023, 60, 60), 365);
        assert_eq!(birthday_days_until(2024, 59, 60), 1);
        assert_eq!(birthday_days_until(2024, 60, 60), 0);
        assert_eq!(birthday_days_until(2100, 59, 60), 0);
        assert_eq!(birthday_days_until(2000, 59, 60), 1);
    }

    #[test]
    fn march_1_birthday_stays_march_1_in_both_years() {
        assert_eq!(birthday_days_until(2023, 60, 61), 0);
        assert_eq!(birthday_days_until(2024, 61, 61), 0);
    }

    #[test]
    fn split_wraps_after_last_day() {
        assert_eq!(next_split_day(0, 0), None);
        assert_eq!(next_split_day(2, 3), Some(2));
        assert_eq!(next_split_day(3, 3), Some(0));
    }
}
