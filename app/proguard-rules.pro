# Keep Shizuku UserService entry point and AIDL stubs
-keep class com.fang.hotspotpilot.service.HotspotService { *; }
-keep class com.fang.hotspotpilot.IHotspotService { *; }
-keep class com.fang.hotspotpilot.IHotspotService$Stub { *; }
-keep class rikka.shizuku.** { *; }
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn org.osmdroid.**
