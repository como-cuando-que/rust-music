use crate::models::SearchFilter;
use serde_json::{json, Value};

pub const WEB_REMIX_ORIGIN: &str = "https://music.youtube.com";
pub const WEB_REMIX_UA: &str =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

pub const YOUTUBE_BASE: &str = "https://www.youtube.com";

pub const IOS_PRODUCER_CLIENT_NAME: &str = "IOS_PRODUCER";
pub const IOS_PRODUCER_CLIENT_VERSION: &str = "0.147.945";
pub const IOS_PRODUCER_UA: &str =
    "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";

pub const IOS_CLIENT_NAME: &str = "IOS";
pub const IOS_CLIENT_VERSION: &str = "20.10.4";
pub const IOS_UA: &str =
    "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";

pub const ANDROID_VR_CLIENT_NAME: &str = "ANDROID_VR";
pub const ANDROID_VR_CLIENT_VERSION: &str = "1.65.10";
pub const ANDROID_VR_UA: &str =
    "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";

pub fn web_remix_context(hl: &str, gl: &str, visitor_data: Option<&str>) -> Value {
    let mut client = json!({
        "clientName": "WEB_REMIX",
        "clientVersion": "1.20261213.16.00",
        "hl": hl,
        "gl": gl,
    });
    if let Some(vd) = visitor_data {
        client["visitorData"] = Value::String(vd.to_string());
    }
    json!({ "client": client })
}

pub fn ios_producer_context(hl: &str, gl: &str) -> Value {
    json!({
        "client": {
            "clientName": IOS_PRODUCER_CLIENT_NAME,
            "clientVersion": IOS_PRODUCER_CLIENT_VERSION,
            "deviceMake": "Apple",
            "deviceModel": "iPhone16,2",
            "osName": "iPhone",
            "osVersion": "18.3.2.22D82",
            "hl": hl,
            "gl": gl,
        }
    })
}

pub fn ios_context(hl: &str, gl: &str, visitor_data: Option<&str>) -> Value {
    let mut client = json!({
        "clientName": IOS_CLIENT_NAME,
        "clientVersion": IOS_CLIENT_VERSION,
        "deviceMake": "Apple",
        "deviceModel": "iPhone16,2",
        "osName": "iPhone",
        "osVersion": "18.3.2.22D82",
        "hl": hl,
        "gl": gl,
    });
    if let Some(vd) = visitor_data {
        client["visitorData"] = Value::String(vd.to_string());
    }
    json!({ "client": client })
}

pub fn android_vr_context(hl: &str, gl: &str, visitor_data: Option<&str>) -> Value {
    let mut client = json!({
        "clientName": ANDROID_VR_CLIENT_NAME,
        "clientVersion": ANDROID_VR_CLIENT_VERSION,
        "deviceMake": "Oculus",
        "deviceModel": "Quest 3",
        "androidSdkVersion": 32,
        "osName": "Android",
        "osVersion": "12L",
        "hl": hl,
        "gl": gl,
    });
    if let Some(vd) = visitor_data {
        client["visitorData"] = Value::String(vd.to_string());
    }
    json!({ "client": client })
}

pub fn search_filter_params(filter: SearchFilter) -> Option<&'static str> {
    match filter {
        SearchFilter::All => None,
        SearchFilter::Songs => Some("EgWKAQIIAWoSEAUQAxAJEA4QBBAKEBAQFRAR"),
        SearchFilter::Videos => Some("EgWKAQIQAWoSEAUQAxAJEA4QBBAKEBAQFRAR"),
        SearchFilter::Albums => Some("EgWKAQIYAWoSEAUQAxAJEA4QBBAKEBAQFRAR"),
        SearchFilter::Artists => Some("EgWKAQIgAWoSEAUQAxAJEA4QBBAKEBAQFRAR"),
        SearchFilter::Playlists => Some("EgeKAQQoAEABahIQBRADEAkQDhAEEAoQEBAVEBE%3D"),
    }
}
