package com.oritong.appliedautopsy.client.ui;

/**
 * Internal client UI hook implemented by {@code AbstractTableRendererMixin} to expose the
 * exact table coordinates and visible row count without hardcoded constants.
 */
public interface AutopsyTableLayoutHook {
    int appliedautopsy$getTableX();

    int appliedautopsy$getTableY();

    int appliedautopsy$getTableRows();
}
