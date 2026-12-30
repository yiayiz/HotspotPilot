package com.fang.hotspotpilot;

interface IHotspotService {
    boolean isHotspotOn();
    int getHotspotStateRaw();
    boolean setHotspot(boolean enable);
    String getWifiStatus();
    String scanWifi();
    String runShell(String command);
    boolean addDozeWhitelist(String pkg);
    boolean isDozeWhitelisted(String pkg);
    String getLastError();
}
