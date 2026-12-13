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
    fn split_wraps_after_last_day() {
        assert_eq!(next_split_day(0, 0), None);
        assert_eq!(next_split_day(2, 3), Some(2));
        assert_eq!(next_split_day(3, 3), Some(0));
    }
}
