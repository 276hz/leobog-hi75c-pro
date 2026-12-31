//! Safe, transport-independent domain layer for LEOBOG Hi75C Pro.
//! Configuration report layouts are deliberately not guessed.

use serde::{Deserialize, Serialize};
use thiserror::Error;

pub const HI75C_PRO_VID: u16 = 0x258A;
pub const HI75C_PRO_PID: u16 = 0x010C;
pub const ISP_VID: u16 = 0x0603;
pub const ISP_PID: u16 = 0x1020;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct UsbIdentity {
    pub vendor_id: u16,
    pub product_id: u16,
}

impl UsbIdentity {
    pub fn is_hi75c_pro_application(&self) -> bool {
        self.vendor_id == HI75C_PRO_VID && self.product_id == HI75C_PRO_PID
    }

    /// ISP identity is recognized for diagnostics only; this crate cannot flash firmware.
    pub fn is_isp_bootloader(&self) -> bool {
        self.vendor_id == ISP_VID && self.product_id == ISP_PID
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct KeyBinding {
    pub source_usage: u16,
    pub target_usage: u16,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct Profile {
    pub schema_version: u32,
    pub name: String,
    pub bindings: Vec<KeyBinding>,
}

impl Profile {
    pub fn validate(&self) -> Result<(), ProfileError> {
        if self.schema_version != 1 { return Err(ProfileError::UnsupportedSchema(self.schema_version)); }
        if self.name.trim().is_empty() || self.name.len() > 48 { return Err(ProfileError::InvalidName); }
        if self.bindings.len() > 128 { return Err(ProfileError::TooManyBindings); }
        for b in &self.bindings {
            if !(0x04..=0xE7).contains(&b.source_usage) || !(0x04..=0xE7).contains(&b.target_usage) {
                return Err(ProfileError::InvalidUsage);
            }
        }
        Ok(())
    }
}

#[derive(Debug, Error, PartialEq, Eq)]
pub enum ProfileError {
    #[error("unsupported profile schema version: {0}")] UnsupportedSchema(u32),
    #[error("profile name must contain 1..=48 bytes")] InvalidName,
    #[error("profile has more than 128 bindings")] TooManyBindings,
    #[error("HID usage is outside the supported keyboard usage range")] InvalidUsage,
}

#[derive(Debug, Error, PartialEq, Eq)]
pub enum ProtocolError {
    #[error("operation is not implemented: configuration report format has not been verified")] UnverifiedCommand,
    #[error("firmware update is disabled in this build")] FirmwareUpdateDisabled,
}

/// Gate for all future device writes. Read-only inspection is allowed now.
pub fn configuration_write_gate(_report: &[u8]) -> Result<(), ProtocolError> { Err(ProtocolError::UnverifiedCommand) }
pub fn firmware_update_gate() -> Result<(), ProtocolError> { Err(ProtocolError::FirmwareUpdateDisabled) }

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn identifies_hi75c_pro() {
        assert!(UsbIdentity { vendor_id: 0x258A, product_id: 0x010C }.is_hi75c_pro_application());
        assert!(!UsbIdentity { vendor_id: 0x0603, product_id: 0x1020 }.is_hi75c_pro_application());
    }
    #[test]
    fn validates_profile() {
        let p = Profile { schema_version: 1, name: "Default".into(), bindings: vec![KeyBinding { source_usage: 0x04, target_usage: 0x05 }] };
        assert!(p.validate().is_ok());
    }
    #[test]
    fn rejects_unverified_writes() {
        assert_eq!(configuration_write_gate(&[0x06]), Err(ProtocolError::UnverifiedCommand));
        assert_eq!(firmware_update_gate(), Err(ProtocolError::FirmwareUpdateDisabled));
    }
}
