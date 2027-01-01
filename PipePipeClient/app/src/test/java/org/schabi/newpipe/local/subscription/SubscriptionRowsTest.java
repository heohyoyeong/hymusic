package org.schabi.newpipe.local.subscription;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.schabi.newpipe.database.subscription.SubscriptionEntity;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.local.subscription.GoogleSubscriptions.Channel;

import java.util.List;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, application = Application.class)
public class SubscriptionRowsTest {
    private final SubscriptionRows rows = new SubscriptionRows();
    private final Channel first = new Channel("UC" + "A".repeat(22), "Alpha", "https://example.org/a");
    private final Channel second = new Channel("UC" + "B".repeat(22), "Bravo", "https://example.org/b");

    private SubscriptionEntity localChannel() {
        var entity = new SubscriptionEntity();
        entity.setName("Local");
        entity.setServiceId(ServiceList.YouTube.getServiceId());
        entity.setUid(42);
        entity.setUrl("https://m.youtube.com/channel/" + first.id + "/?source=local");
        return entity;
    }

    @Test public void manualChannelsTakePrecedenceAndRemainAfterDisconnect() {
        var manual = localChannel();
        var result = rows.merge(List.of(manual), List.of(first, second, second));
        assertEquals(2, result.size());
        assertTrue(result.get(0).getFromGoogle());
        assertEquals("Bravo", result.get(0).getInfoItem().getName());
        assertEquals(second.thumbnail, result.get(0).getInfoItem().getThumbnailUrl());
        assertEquals(second.url(), result.get(0).getInfoItem().getUrl());
        assertFalse(result.get(1).getFromGoogle());
        assertEquals(42L, result.get(1).getId());
        var disconnected = rows.merge(List.of(manual), List.of());
        assertEquals(1, disconnected.size());
        assertEquals("Local", disconnected.get(0).getInfoItem().getName());
        assertEquals(42L, disconnected.get(0).getId());
    }

    @Test public void refreshedRowsKeepStableIdsAndDropMissingChannels() {
        var list = rows.merge(List.of(), List.of(second, first));
        assertEquals(2, list.size());
        assertNotEquals(list.get(0).getId(), list.get(1).getId());
        assertTrue(list.get(1).getId() < -1);
        var renamed = new Channel(second.id, "New", second.thumbnail);
        var updated = rows.merge(List.of(), List.of(renamed));
        assertEquals(1, updated.size());
        assertEquals(list.get(1).getId(), updated.get(0).getId());
        assertEquals("New", updated.get(0).getInfoItem().getName());
        assertTrue(rows.merge(List.of(), List.of()).isEmpty());
    }

    @Test public void unrelatedServiceCannotMaskAnEqualChannelId() {
        var other = localChannel();
        other.setServiceId(ServiceList.BiliBili.getServiceId());
        var result = rows.merge(List.of(other), List.of(first));
        assertEquals(2, result.size());
        assertEquals(ServiceList.YouTube.getServiceId(), result.get(0).getInfoItem().getServiceId());
        assertEquals(ServiceList.BiliBili.getServiceId(), result.get(1).getInfoItem().getServiceId());
    }
}
