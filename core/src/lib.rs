/// Inputs are local calendar epoch days, never timestamps divided by 24 hours.
pub fn days_until(today: i32, event: i32) -> i64 {
    i64::from(event) - i64::from(today)
}

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_app_muna_MainActivity_daysUntil(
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

#[cfg(target_os = "android")]
#[no_mangle]
pub extern "system" fn Java_app_muna_DateList_birthdayDaysUntil(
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
