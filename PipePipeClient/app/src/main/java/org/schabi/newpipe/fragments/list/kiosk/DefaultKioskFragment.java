package org.schabi.newpipe.fragments.list.kiosk;

import android.content.Context;
import android.os.Bundle;

import org.schabi.newpipe.R;
import org.schabi.newpipe.error.ErrorInfo;
import org.schabi.newpipe.error.UserAction;
import org.schabi.newpipe.extractor.exceptions.ExtractionException;
import org.schabi.newpipe.extractor.kiosk.KioskList;
import org.schabi.newpipe.extractor.ListInfo;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.util.KioskTranslator;
import org.schabi.newpipe.util.ServiceHelper;

import java.util.Collections;
import java.util.List;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.Disposable;

public class DefaultKioskFragment extends KioskFragment {

    private Disposable historyObserver;
    private PersonalizedFeed.History history;
    private boolean rebind;
    private int rotation;

    @Override
    public void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (serviceId < 0) {
            updateSelectedDefaultKiosk();
        }
        if (serviceId == ServiceList.YouTube.getServiceId()) {
            name = kioskTranslatedName = getString(R.string.hy_home_title);
        }
    }

    @Override
    protected void doInitialLoadLogic() {
        // Wait for Room before showing a restored list. History may have been cleared in Settings.
        rebind = true;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (serviceId != ServiceHelper.getSelectedServiceId(requireContext())) {
            updateSelectedDefaultKiosk();
            history = null;
        }
        if (historyObserver != null) historyObserver.dispose();
        historyObserver = HomeRecommendations.observe(requireContext().getApplicationContext(), serviceId)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::onTopics, ignored -> onTopics(PersonalizedFeed.History.EMPTY));
    }

    private void onTopics(final PersonalizedFeed.History latest) {
        if (latest.isEmpty()) HomeRecommendations.retain(Collections.emptyList());
        if (!latest.equals(history)) {
            history = latest;
            rotation = 0;
            currentNextPage = null;
            startLoading(false);
        } else if (rebind) {
            super.doInitialLoadLogic();
        }
        rebind = false;
    }

    @Override
    public void onPause() {
        if (historyObserver != null) {
            historyObserver.dispose();
            historyObserver = null;
        }
        super.onPause();
    }

    @Override
    public Single<ListInfo<StreamInfoItem>> loadResult(final boolean forceReload) {
        final Context context = requireContext().getApplicationContext();
        final Single<ListInfo<StreamInfoItem>> fallback = super.loadResult(forceReload);
        if (serviceId != ServiceList.YouTube.getServiceId() || history == null
                || history.isEmpty()) {
            return fallback;
        }
        final int service = serviceId;
        final String homeUrl = url;
        final String title = getString(R.string.hy_home_title);
        if (forceReload) rotation = (rotation + 1) % Math.max(24, history.subscriptions().size());
        final int page = rotation;
        final Single<PersonalizedFeed.History> current = forceReload
                ? HomeRecommendations.observe(context, service).firstOrError() : Single.just(history);
        return current.flatMap(data -> HomeRecommendations.load(context, service, data, forceReload, page))
                .onErrorReturnItem(Collections.emptyList())
                .flatMap(videos -> videos.isEmpty() || !HomeRecommendations.enabled(context)
                        ? fallback : Single.just(new RecommendedPage(service, homeUrl, title, videos)));
    }

    // Keep the shared default feed and its continuation token untouched.
    private static final class RecommendedPage extends ListInfo<StreamInfoItem> {
        RecommendedPage(final int serviceId, final String url, final String title,
                        final List<StreamInfoItem> items) {
            super(serviceId, "hy-recommended", url, url, title,
                    Collections.emptyList(), Collections.emptyList());
            setRelatedItems(items);
        }
    }

    private void updateSelectedDefaultKiosk() {
        try {
            serviceId = ServiceHelper.getSelectedServiceId(requireContext());

            final KioskList kioskList = NewPipe.getService(serviceId).getKioskList();
            kioskId = kioskList.getDefaultKioskId();
            url = kioskList.getListLinkHandlerFactoryByType(kioskId).fromId(kioskId).getUrl();

            kioskTranslatedName = KioskTranslator.getTranslatedKioskName(kioskId, requireContext());
            name = kioskTranslatedName;

            currentInfo = null;
            currentNextPage = null;
        } catch (final ExtractionException e) {
            showError(new ErrorInfo(e, UserAction.REQUESTED_KIOSK,
                    "Loading default kiosk for selected service"));
        }
    }
}
