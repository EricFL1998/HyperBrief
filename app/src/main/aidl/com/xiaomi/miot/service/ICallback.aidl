package com.xiaomi.miot.service;

import android.os.Bundle;

interface ICallback {
    void onSuccess(in Bundle result);
    void onFailure(in Bundle result);
}
