# zlcam-android

找事 App 组件库 · [github.com/unthetc/zlcam-android](https://github.com/unthetc/zlcam-android)

下载找事 App：[官网](https://quzhaoshi.com/) · [应用宝](https://a.app.qq.com/o/simple.jsp?pkgname=com.guairongyi.zs) · [华为应用市场](https://appgallery.huawei.com/app/detail?id=com.guairongyi.zs) · [华为下载](https://url.cloud.huawei.com/AI61su9Lgc) · [小米应用商店](https://app.xiaomi.com/details?id=com.guairongyi.zs) · [OPPO 软件商店](https://m.malink.cn/s/JRZR3u) · [vivo 应用商店](https://m.malink.cn/s/JRZR3u)

Watermark camera for Android: live preview overlay, draggable card, multi-skin bake, optional logo and weather.

## Host integration

```kotlin
ZlWatermarkCameraScreen(
  ownerKey = userId,
  locationPort = myLocationPort, // optional
  showPublishAction = true,
  onSendChat = { path -> /* upload & forward */ },
  onPublish = { path -> /* open composer */ },
  onBack = { finish() },
)
```

Network use is limited to optional Open-Meteo weather.

## Modules

- `zlwatermarkcamera` — library
- `sample` — toast callbacks + `GeocoderLocationLinePort` (no map SDK)

```kotlin
// settings.gradle.kts
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}

// module build.gradle.kts
implementation("com.github.unthetc:zlcam-android:0.1.0")
```

## License

Apache-2.0. See `LICENSE` and `NOTICE`.
