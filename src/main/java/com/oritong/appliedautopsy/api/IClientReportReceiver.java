package com.oritong.appliedautopsy.api;

/**
 * Client-side bridge implemented by Visual-2D to receive diagnostic reports from networking or mocks.
 */
@FunctionalInterface
public interface IClientReportReceiver {
    void onReportReceived(AutopsyReport report);
}
