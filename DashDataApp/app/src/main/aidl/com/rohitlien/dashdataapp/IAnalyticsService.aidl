// IAnalyticsService.aidl
package com.rohitlien.dashdataapp;

import com.rohitlien.anakytics.DeviceData;

interface IAnalyticsService {
    DeviceData getCurrentStats();
}
