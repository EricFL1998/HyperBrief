package com.xiaomi.miot.service;

interface IMiuiService {
    boolean isLogin();
    String getDeviceList();
    String getDeviceDesc(String did);
    int getDeviceCount();
    boolean setDeviceOn(String did, boolean on);
}
