package ai.hams.fakeservices.service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

/**
 * What the fake CRM saved and what the fake webhook receiver got, by Idempotency-Key. A CRM update
 * with a key that was already saved is not saved again; a webhook with a known key is counted as a
 * duplicate delivery.
 */
@Component
public class SideEffectStore {

    private final ConcurrentHashMap<String, String> crmUpdatesByKey = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> webhookDeliveriesByKey = new ConcurrentHashMap<>();
    private final AtomicLong crmDuplicatesSuppressed = new AtomicLong();
    private final AtomicLong crmSaveThenError = new AtomicLong();
    private final AtomicLong webhookDuplicates = new AtomicLong();

    /** @return true if this key was saved now, false if it was saved before (duplicate suppressed) */
    public boolean saveCrmUpdate(String idempotencyKey, String summary) {
        boolean savedNow = crmUpdatesByKey.putIfAbsent(idempotencyKey, summary == null ? "" : summary) == null;
        if (!savedNow) {
            crmDuplicatesSuppressed.incrementAndGet();
        }
        return savedNow;
    }

    /** Counts a CRM update that was saved but answered 500. */
    public void countCrmSaveThenError() {
        crmSaveThenError.incrementAndGet();
    }

    /** @return true if this key was delivered before */
    public boolean recordWebhook(String idempotencyKey) {
        long deliveries = webhookDeliveriesByKey.computeIfAbsent(idempotencyKey, key -> new AtomicLong())
                .incrementAndGet();
        boolean duplicate = deliveries > 1;
        if (duplicate) {
            webhookDuplicates.incrementAndGet();
        }
        return duplicate;
    }

    /** Number of distinct CRM updates saved. */
    public int crmUniqueKeys() {
        return crmUpdatesByKey.size();
    }

    /** Number of repeated CRM updates that were not saved again. */
    public long crmDuplicatesSuppressed() {
        return crmDuplicatesSuppressed.get();
    }

    /** Number of save-then-error answers. */
    public long crmSaveThenError() {
        return crmSaveThenError.get();
    }

    /** Number of distinct webhooks received. */
    public int webhookUniqueKeys() {
        return webhookDeliveriesByKey.size();
    }

    /** Number of repeated webhook deliveries. */
    public long webhookDuplicates() {
        return webhookDuplicates.get();
    }

    /** Clears the stored updates, deliveries and counters. */
    public void reset() {
        crmUpdatesByKey.clear();
        webhookDeliveriesByKey.clear();
        crmDuplicatesSuppressed.set(0);
        crmSaveThenError.set(0);
        webhookDuplicates.set(0);
    }
}
