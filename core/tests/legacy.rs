use muna_core::{birthday_days_until, days_until, next_split_day};
use std::{hint::black_box, time::Instant};

const SIZES: [usize; 3] = [100, 1_000, 10_000];
// 2024-03-01 UTC, expressed as local calendar inputs like DateList.java.
const TODAY: i32 = 19_783;

struct Fixture {
    json: String,
    dates: Vec<i32>,
    birthdays: Vec<i32>,
}

fn legacy(size: usize) -> Fixture {
    // Keep Java's ISO strings alongside the inputs Java passes to Rust.
    let notes = "x".repeat(4096);
    let block = format!(
        r#"{{"title":"Event","date":"2024-03-02"}},
{{"name":"Contact","birthday":"2000-02-29","notes":""}},
{{"title":"Event","date":"2024-02-29"}},
{{"name":"Contact","notes":"{notes}"}},
{{"title":"Today","date":"2024-03-01"}},
{{"name":"Contact","birthday":"1999-03-01","notes":""}},
{{"title":"Event","date":"2024-02-29"}},
{{"name":"Other","birthday":"1999-12-31","notes":""}},
{{"title":"New year","date":"2025-01-01"}},
{{"name":"Other","birthday":"1999-01-01","notes":""}}"#
    );
    let blocks = size / 10;
    assert_eq!(blocks * 10, size);
    Fixture {
        json: format!("[{}]", vec![block.as_str(); blocks].join(",")),
        dates: [19_784, 19_782, 19_783, 19_782, 20_089].repeat(blocks),
        birthdays: [60, 61, 366, 1].repeat(blocks),
    }
}

fn countdown(day: i32) -> i64 {
    days_until(TODAY, day)
}

fn recurrence(day: i32) -> i32 {
    birthday_days_until(2024, 61, day)
}

#[test]
fn legacy_countdowns_preserve_duplicates_and_skip_contacts_without_birthdays() {
    for size in SIZES {
        let data = legacy(size);
        assert_eq!(data.json.matches("\"title\":").count(), data.dates.len());
        assert_eq!(data.json.matches("\"name\":").count(), size / 2);
        assert_eq!(
            data.json.matches("\"birthday\":").count(),
            data.birthdays.len()
        );
        assert_eq!(
            data.dates.into_iter().map(countdown).collect::<Vec<_>>(),
            [1, -1, 0, -1, 306].repeat(size / 10)
        );
        assert_eq!(
            data.birthdays
                .into_iter()
                .map(recurrence)
                .collect::<Vec<_>>(),
            [364, 0, 305, 306].repeat(size / 10)
        );
    }
}

#[test]
fn countdown_spans_full_java_epoch_day_range() {
    assert_eq!(days_until(i32::MIN, i32::MAX), 4_294_967_295);
    assert_eq!(days_until(i32::MAX, i32::MIN), -4_294_967_295);
}

#[test]
fn split_uses_full_completion_count_before_wrapping() {
    assert_eq!(next_split_day(1 << 32, 3), Some(1));
    assert_eq!(next_split_day(u64::MAX, 0), None);
}

fn measure<T: Copy + Eq + std::fmt::Debug>(
    size: usize,
    name: &str,
    inputs: &[i32],
    rule: impl Fn(i32) -> T,
    expected: &[T],
) {
    let repeats = 100_000 / size;
    let mut output = vec![expected[0]; inputs.len()];
    let mut sample = || {
        let start = Instant::now();
        for _ in 0..repeats {
            for (&day, result) in black_box(inputs).iter().zip(&mut output) {
                *result = rule(day);
            }
            black_box(&output);
        }
        let ns = start.elapsed().as_nanos() as f64 / repeats as f64;
        assert_eq!(output.as_slice(), expected);
        ns
    };
    for _ in 0..10 {
        sample();
    }
    let mut warm = std::array::from_fn::<_, 101, _>(|_| sample());
    warm.sort_unstable_by(f64::total_cmp);
    println!(
        "{size} records {name} ({} calls): warm median {:.1} ns, p95 {:.1} ns per dataset",
        inputs.len(),
        warm[50],
        warm[95]
    );
}

#[test]
#[ignore = "host timings; run with --release -- --ignored --nocapture"]
fn release_timings() {
    assert!(!cfg!(debug_assertions), "use --release");
    for size in SIZES {
        let data = legacy(size);
        measure(
            size,
            "days_until",
            &data.dates,
            countdown,
            &[1, -1, 0, -1, 306].repeat(size / 10),
        );
        measure(
            size,
            "birthday_days_until",
            &data.birthdays,
            recurrence,
            &[364, 0, 305, 306].repeat(size / 10),
        );
    }
}
