package org.schabi.newpipe.local.subscription

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MediatorLiveData
import androidx.lifecycle.MutableLiveData
import com.xwray.groupie.Group
import io.reactivex.rxjava3.core.Flowable
import io.reactivex.rxjava3.schedulers.Schedulers
import org.schabi.newpipe.database.subscription.SubscriptionEntity
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.local.feed.FeedDatabaseManager
import org.schabi.newpipe.local.subscription.item.ChannelItem
import org.schabi.newpipe.local.subscription.item.FeedGroupCardItem
import org.schabi.newpipe.util.DEFAULT_THROTTLE_TIMEOUT
import java.util.concurrent.TimeUnit

class SubscriptionViewModel(application: Application) : AndroidViewModel(application) {
    private var feedDatabaseManager: FeedDatabaseManager = FeedDatabaseManager(application)
    private var subscriptionManager = SubscriptionManager(application)

    private val mutableStateLiveData = MutableLiveData<SubscriptionState>()
    private val mutableFeedGroupsLiveData = MutableLiveData<List<Group>>()
    val stateLiveData: LiveData<SubscriptionState> = mutableStateLiveData
    val feedGroupsLiveData: LiveData<List<Group>> = mutableFeedGroupsLiveData

    private val searchQuery = MutableLiveData<String>()
    val filteredSubscriptionsLiveData = MediatorLiveData<List<Group>>()

    init {
        // Setup the filtering logic
        filteredSubscriptionsLiveData.addSource(stateLiveData) { state ->
            if (state is SubscriptionState.LoadedState) {
                applyFilter(state.subscriptions, searchQuery.value)
            }
        }

        filteredSubscriptionsLiveData.addSource(searchQuery) { query ->
            val currentState = stateLiveData.value
            if (currentState is SubscriptionState.LoadedState) {
                applyFilter(currentState.subscriptions, query)
            }
        }
    }

    fun updateSearchQuery(query: String?) {
        searchQuery.value = query
    }

    fun getCurrentSearchQuery(): String {
        return searchQuery.value ?: ""
    }

    private fun applyFilter(subscriptions: List<Group>, query: String?) {
        if (query.isNullOrBlank()) {
            filteredSubscriptionsLiveData.value = subscriptions
            return
        }

        val lowercaseQuery = query.lowercase()
        val filteredList = subscriptions.filter { group ->
            when (group) {
                is ChannelItem -> {
                    group.infoItem.name.lowercase().contains(lowercaseQuery)
                }
                else -> true // Keep other items
            }
        }

        filteredSubscriptionsLiveData.value = filteredList
    }


    private var feedGroupItemsDisposable = feedDatabaseManager.groups()
        .throttleLatest(DEFAULT_THROTTLE_TIMEOUT, TimeUnit.MILLISECONDS)
        .map { it.map(::FeedGroupCardItem) }
        .subscribeOn(Schedulers.io())
        .subscribe(
            { mutableFeedGroupsLiveData.postValue(it) },
            { mutableStateLiveData.postValue(SubscriptionState.ErrorState(it)) }
        )

    private val rows = SubscriptionRows()
    private val stateItemsDisposable = Flowable.combineLatest(
        subscriptionManager.subscriptions()
            .throttleLatest(DEFAULT_THROTTLE_TIMEOUT, TimeUnit.MILLISECONDS, true),
        GoogleSubscriptions.changes()
            .observeOn(Schedulers.io())
            .map { GoogleSubscriptions.channels(application) },
        rows::merge
    )
        .subscribeOn(Schedulers.io())
        .subscribe(
            { mutableStateLiveData.postValue(SubscriptionState.LoadedState(it)) },
            { mutableStateLiveData.postValue(SubscriptionState.ErrorState(it)) }
        )

    override fun onCleared() {
        super.onCleared()
        stateItemsDisposable.dispose()
        feedGroupItemsDisposable.dispose()
    }

    sealed class SubscriptionState {
        data class LoadedState(val subscriptions: List<Group>) : SubscriptionState()
        data class ErrorState(val error: Throwable? = null) : SubscriptionState()
    }
}

/** Presentation only. Account channels never become local subscriptions or group members. */
internal class SubscriptionRows {
    private val channelUrl = Regex(
        """https?://(?:[a-z0-9-]+\.)?youtube\.com/channel/([A-Za-z0-9_-]+)(?:[/?#].*)?""",
        RegexOption.IGNORE_CASE
    )
    private val rowIds = mutableMapOf<String, Long>()
    // Reserve a separate ID range from Room's positive IDs and Groupie's auto-generated IDs.
    private var nextId = Long.MIN_VALUE / 2

    fun merge(
        local: List<SubscriptionEntity>,
        account: List<GoogleSubscriptions.Channel>
    ): List<ChannelItem> {
        val items = local.mapTo(ArrayList(local.size + account.size)) { entity ->
            ChannelItem(entity.toChannelInfoItem(), entity.uid, ChannelItem.ItemVersion.MINI)
        }
        if (account.isEmpty()) {
            rowIds.clear()
            return items
        }

        val youtube = ServiceList.YouTube.serviceId
        val seen = local.asSequence()
            .filter { it.serviceId == youtube }
            .mapNotNull { channelUrl.matchEntire(it.url.orEmpty())?.groupValues?.get(1) }
            .toHashSet()

        rowIds.keys.retainAll(account.mapTo(HashSet()) { it.id })
        for (channel in account) {
            if (!seen.add(channel.id)) continue
            val info = ChannelInfoItem(youtube, channel.url(), channel.title).apply {
                uploaderId = channel.id
                thumbnailUrl = channel.thumbnail
            }
            items.add(
                ChannelItem(
                    info,
                    rowIds.getOrPut(channel.id) { nextId++ },
                    ChannelItem.ItemVersion.MINI,
                    fromGoogle = true
                )
            )
        }
        items.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.infoItem.name.orEmpty() })
        return items
    }
}
