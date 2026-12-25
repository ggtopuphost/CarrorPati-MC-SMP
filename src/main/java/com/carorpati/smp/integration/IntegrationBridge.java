package com.carorpati.smp.integration;

public interface IntegrationBridge {
    String pluginName();
    boolean isAvailable();
    String statusSummary();
}
