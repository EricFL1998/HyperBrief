package com.xiaomi.miot.service;

import com.xiaomi.miot.service.ICallback;

interface IMiuiService {
    void isLogin(ICallback callback);
    void getDeviceList(ICallback callback);
    void setDeviceOn(String did, boolean on, ICallback callback);
}
