package com.rohitlien.anakyticsservice;

import com.rohitlien.anakyticsservice.DeviceData;

interface IAnalyticsService {
    /**
     * Returns current analytics metrics stored
     */
    DeviceData getCurrentStats();
}
