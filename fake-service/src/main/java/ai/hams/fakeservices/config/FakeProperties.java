package ai.hams.fakeservices.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Fault and latency settings, from application.yml ({@code fake.*}); /admin/config can change some at runtime. */
@Component
@ConfigurationProperties(prefix = "fake")
public class FakeProperties {

    private volatile long minDelayMs = 1000;
    private volatile long maxDelayMs = 20000;
    private volatile double errorRate = 0.03;
    private volatile double rateLimit429Rate = 0.01;
    private volatile double timeoutRate = 0.02;
    private volatile long timeoutDelayMs = 30000;
    private volatile boolean enforceProviderLimits = true;
    private volatile int maxInFlight = 50;
    private volatile int maxPerMinute = 1000;
    private volatile long sideEffectMinDelayMs = 50;
    private volatile long sideEffectMaxDelayMs = 300;
    private volatile long slowDelayMs = 12000;
    private volatile double crmErrorRate = 0.05;
    private volatile double crmSaveThenErrorRate = 0.05;
    private volatile double crmSlowRate = 0.03;
    private volatile double webhookErrorRate = 0.05;
    private volatile double webhookSlowRate = 0.03;
    private volatile long downtimePeriodSeconds = 0;
    private volatile long downtimeDurationSeconds = 0;

    /** Shortest provider delay in ms. */
    public long getMinDelayMs() {
        return minDelayMs;
    }

    /** Changes: shortest provider delay in ms. */
    public void setMinDelayMs(long minDelayMs) {
        this.minDelayMs = minDelayMs;
    }

    /** Longest provider delay in ms. */
    public long getMaxDelayMs() {
        return maxDelayMs;
    }

    /** Changes: longest provider delay in ms. */
    public void setMaxDelayMs(long maxDelayMs) {
        this.maxDelayMs = maxDelayMs;
    }

    /** Chance a provider call answers 500/503. */
    public double getErrorRate() {
        return errorRate;
    }

    /** Changes: chance a provider call answers 500/503. */
    public void setErrorRate(double errorRate) {
        this.errorRate = errorRate;
    }

    /** Chance a provider call answers an injected 429. */
    public double getRateLimit429Rate() {
        return rateLimit429Rate;
    }

    /** Changes: chance a provider call answers an injected 429. */
    public void setRateLimit429Rate(double rateLimit429Rate) {
        this.rateLimit429Rate = rateLimit429Rate;
    }

    /** Chance a provider call hangs and then answers 504. */
    public double getTimeoutRate() {
        return timeoutRate;
    }

    /** Changes: chance a provider call hangs and then answers 504. */
    public void setTimeoutRate(double timeoutRate) {
        this.timeoutRate = timeoutRate;
    }

    /** How long a hanging provider call waits. */
    public long getTimeoutDelayMs() {
        return timeoutDelayMs;
    }

    /** Changes: how long a hanging provider call waits. */
    public void setTimeoutDelayMs(long timeoutDelayMs) {
        this.timeoutDelayMs = timeoutDelayMs;
    }

    /** Whether requests over the account limits get 429. */
    public boolean isEnforceProviderLimits() {
        return enforceProviderLimits;
    }

    /** Changes: whether requests over the account limits get 429. */
    public void setEnforceProviderLimits(boolean enforceProviderLimits) {
        this.enforceProviderLimits = enforceProviderLimits;
    }

    /** Provider account limit: requests at the same time. */
    public int getMaxInFlight() {
        return maxInFlight;
    }

    /** Changes: provider account limit: requests at the same time. */
    public void setMaxInFlight(int maxInFlight) {
        this.maxInFlight = maxInFlight;
    }

    /** Provider account limit: requests started per 60 s. */
    public int getMaxPerMinute() {
        return maxPerMinute;
    }

    /** Changes: provider account limit: requests started per 60 s. */
    public void setMaxPerMinute(int maxPerMinute) {
        this.maxPerMinute = maxPerMinute;
    }

    /** Shortest CRM/webhook delay in ms. */
    public long getSideEffectMinDelayMs() {
        return sideEffectMinDelayMs;
    }

    /** Changes: shortest CRM/webhook delay in ms. */
    public void setSideEffectMinDelayMs(long sideEffectMinDelayMs) {
        this.sideEffectMinDelayMs = sideEffectMinDelayMs;
    }

    /** Longest CRM/webhook delay in ms. */
    public long getSideEffectMaxDelayMs() {
        return sideEffectMaxDelayMs;
    }

    /** Changes: longest CRM/webhook delay in ms. */
    public void setSideEffectMaxDelayMs(long sideEffectMaxDelayMs) {
        this.sideEffectMaxDelayMs = sideEffectMaxDelayMs;
    }

    /** Extra delay of a slow CRM/webhook answer. */
    public long getSlowDelayMs() {
        return slowDelayMs;
    }

    /** Changes: extra delay of a slow CRM/webhook answer. */
    public void setSlowDelayMs(long slowDelayMs) {
        this.slowDelayMs = slowDelayMs;
    }

    /** Chance the CRM answers 500 without saving. */
    public double getCrmErrorRate() {
        return crmErrorRate;
    }

    /** Changes: chance the CRM answers 500 without saving. */
    public void setCrmErrorRate(double crmErrorRate) {
        this.crmErrorRate = crmErrorRate;
    }

    /** Chance the CRM saves and still answers 500. */
    public double getCrmSaveThenErrorRate() {
        return crmSaveThenErrorRate;
    }

    /** Changes: chance the CRM saves and still answers 500. */
    public void setCrmSaveThenErrorRate(double crmSaveThenErrorRate) {
        this.crmSaveThenErrorRate = crmSaveThenErrorRate;
    }

    /** Chance the CRM answers slowly. */
    public double getCrmSlowRate() {
        return crmSlowRate;
    }

    /** Changes: chance the CRM answers slowly. */
    public void setCrmSlowRate(double crmSlowRate) {
        this.crmSlowRate = crmSlowRate;
    }

    /** Chance the webhook receiver answers 500. */
    public double getWebhookErrorRate() {
        return webhookErrorRate;
    }

    /** Changes: chance the webhook receiver answers 500. */
    public void setWebhookErrorRate(double webhookErrorRate) {
        this.webhookErrorRate = webhookErrorRate;
    }

    /** Chance the webhook receiver answers slowly. */
    public double getWebhookSlowRate() {
        return webhookSlowRate;
    }

    /** Changes: chance the webhook receiver answers slowly. */
    public void setWebhookSlowRate(double webhookSlowRate) {
        this.webhookSlowRate = webhookSlowRate;
    }

    /** Length of the CRM/webhook downtime cycle in seconds (0 = never down). */
    public long getDowntimePeriodSeconds() {
        return downtimePeriodSeconds;
    }

    /** Changes: length of the CRM/webhook downtime cycle in seconds (0 = never down). */
    public void setDowntimePeriodSeconds(long downtimePeriodSeconds) {
        this.downtimePeriodSeconds = downtimePeriodSeconds;
    }

    /** Seconds CRM/webhook are down at the start of each cycle. */
    public long getDowntimeDurationSeconds() {
        return downtimeDurationSeconds;
    }

    /** Changes: seconds CRM/webhook are down at the start of each cycle. */
    public void setDowntimeDurationSeconds(long downtimeDurationSeconds) {
        this.downtimeDurationSeconds = downtimeDurationSeconds;
    }
}
