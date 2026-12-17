//! Portable backup format v1: "MUNA", version, kdf, argon2id params, salt,
//! nonce, then AES-256-GCM ciphertext+tag. All integers little-endian.
//! The 46-byte header is the GCM additional authenticated data.

use aes_gcm::aead::{Aead, KeyInit, Payload};
use aes_gcm::{Aes256Gcm, Nonce};
use argon2::{Algorithm, Argon2, Params, Version};
use zeroize::Zeroizing;

use crate::records;

/// Header (46 bytes) plus the GCM tag (16 bytes) overhead per document.
pub const MAX_FILE: usize = records::MAX_BYTES + 62;

const HEADER_LEN: usize = 46;
const MIN_FILE: usize = HEADER_LEN + 16;
const SALT_LEN: usize = 16;
const NONCE_LEN: usize = 12;
const KEY_LEN: usize = 32;
const DEFAULT_M_COST: u32 = 65_536;
const DEFAULT_T_COST: u32 = 3;
const DEFAULT_P_COST: u32 = 1;

fn valid_password(password: &[u8]) -> bool {
    (8..=128).contains(&password.len())
}

fn derive_key(
    password: &[u8],
    salt: &[u8],
    m_cost: u32,
    t_cost: u32,
    p_cost: u32,
) -> Option<Zeroizing<[u8; KEY_LEN]>> {
    let params = Params::new(m_cost, t_cost, p_cost, Some(KEY_LEN)).ok()?;
    let argon2 = Argon2::new(Algorithm::Argon2id, Version::V0x13, params);
    let mut key = Zeroizing::new([0u8; KEY_LEN]);
    argon2.hash_password_into(password, salt, &mut *key).ok()?;
    Some(key)
}

/// Encrypt a validated v2 document into a fresh backup file.
pub fn seal(document: &[u8], password: &[u8]) -> Option<Vec<u8>> {
    if !valid_password(password) || records::project(document, 0).is_none() {
        return None;
    }
    let mut salt = [0u8; SALT_LEN];
    let mut nonce = [0u8; NONCE_LEN];
    getrandom::getrandom(&mut salt).ok()?;
    getrandom::getrandom(&mut nonce).ok()?;
    let mut file = Vec::with_capacity(HEADER_LEN + document.len() + 16);
    file.extend_from_slice(b"MUNA");
    file.push(1); // format version
    file.push(1); // kdf: argon2id
    file.extend_from_slice(&DEFAULT_M_COST.to_le_bytes());
    file.extend_from_slice(&DEFAULT_T_COST.to_le_bytes());
    file.extend_from_slice(&DEFAULT_P_COST.to_le_bytes());
    file.extend_from_slice(&salt);
    file.extend_from_slice(&nonce);
    let key = derive_key(
        password,
        &salt,
        DEFAULT_M_COST,
        DEFAULT_T_COST,
        DEFAULT_P_COST,
    )?;
    let cipher = Aes256Gcm::new_from_slice(&*key).ok()?;
    let payload = Payload {
        msg: document,
        aad: &file,
    };
    let mut ciphertext = cipher.encrypt(Nonce::from_slice(&nonce), payload).ok()?;
    file.append(&mut ciphertext);
    Some(file)
}

/// Decrypt a backup file and validate the document before returning it.
pub fn open(file: &[u8], password: &[u8]) -> Option<Vec<u8>> {
    // Bound lengths before any allocation or key derivation.
    if file.len() < MIN_FILE || file.len() > MAX_FILE || !valid_password(password) {
        return None;
    }
    if &file[0..4] != b"MUNA" || file[4] != 1 || file[5] != 1 {
        return None;
    }
    let m_cost = u32::from_le_bytes(file[6..10].try_into().ok()?);
    let t_cost = u32::from_le_bytes(file[10..14].try_into().ok()?);
    let p_cost = u32::from_le_bytes(file[14..18].try_into().ok()?);
    if !(8..=262_144).contains(&m_cost) || !(1..=10).contains(&t_cost) || !(1..=4).contains(&p_cost)
    {
        return None;
    }
    let key = derive_key(password, &file[18..34], m_cost, t_cost, p_cost)?;
    let cipher = Aes256Gcm::new_from_slice(&*key).ok()?;
    let payload = Payload {
        msg: &file[HEADER_LEN..],
        aad: &file[..HEADER_LEN],
    };
    let document = Zeroizing::new(
        cipher
            .decrypt(Nonce::from_slice(&file[34..46]), payload)
            .ok()?,
    );
    records::project(&document, 0)?;
    Some(document.to_vec())
}
