package org.schabi.newpipe.local.subscription

import android.accounts.AccountManager
import android.app.Activity
import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import org.schabi.newpipe.R
import org.schabi.newpipe.settings.SettingsActivity
import org.schabi.newpipe.util.ThemeHelper

/** Shared by the Subscriptions screen and Settings > Login. */
class GoogleSubscriptionPanel : Fragment(R.layout.hy_subscription_panel) {
    private val sync = GoogleSubscriptionSync
    private var awaitingAccount: String? = null

    private val choose = registerForActivityResult(StartActivityForResult()) { result ->
        val account = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (result.resultCode == Activity.RESULT_OK && !account.isNullOrBlank() &&
            result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_TYPE) == "com.google") {
            sync.sync(requireContext(), account, true)
        } else {
            sync.status.value = R.string.hy_sub_cancelled
        }
    }

    private val authorize = registerForActivityResult(StartIntentSenderForResult()) { result ->
        val name = awaitingAccount
        awaitingAccount = null
        if (result.resultCode == Activity.RESULT_OK && result.data != null && !name.isNullOrBlank()) {
            sync.sync(requireContext(), name, true, result.data)
        } else {
            sync.status.value = if (result.resultCode == Activity.RESULT_CANCELED)
                R.string.hy_sub_cancelled else R.string.hy_sub_auth_error
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        awaitingAccount = savedInstanceState?.getString("pendingAccount")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        awaitingAccount?.let { outState.putString("pendingAccount", it) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val start = view.findViewById<Button>(R.id.hy_sync_start)
        val manage = view.findViewById<View>(R.id.hy_sync_manage)
        val label = view.findViewById<TextView>(R.id.hy_sync_status)
        start.setOnClickListener {
            val name = GoogleSubscriptions.account(requireContext())
            if (name.isEmpty()) explain() else sync.sync(requireContext(), name, true)
        }
        manage.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.hy_sub_manage)
                .setMessage(getString(R.string.hy_sub_remove_message,
                    GoogleSubscriptions.account(requireContext())))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.hy_sub_disconnect) { _, _ ->
                    sync.disconnect(requireContext())
                }.show()
        }
        sync.status.observe(viewLifecycleOwner) { status ->
            val ctx = requireContext()
            val linked = GoogleSubscriptions.account(ctx).isNotEmpty()
            val count = GoogleSubscriptions.count(ctx)
            val updated = GoogleSubscriptions.updated(ctx)
            start.isEnabled = !sync.busy
            start.setText(if (linked && !GoogleSubscriptions.needsConsent(ctx))
                R.string.hy_sub_refresh else R.string.hy_sub_link)
            manage.visibility = if (linked) View.VISIBLE else View.GONE
            label.text = when {
                status != 0 && updated > 0 && !sync.busy ->
                    getString(R.string.hy_sub_cache, getString(status), count)
                status != 0 -> getString(status)
                !linked -> getString(R.string.hy_sub_short)
                updated == 0L -> getString(R.string.hy_sub_approval)
                count == 0 -> getString(R.string.hy_sub_empty)
                else -> getString(R.string.hy_sub_summary, count,
                    DateUtils.formatDateTime(ctx, updated, DateUtils.FORMAT_SHOW_DATE or
                        DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH))
            }
        }
        sync.prompt.observe(viewLifecycleOwner) { if (isResumed) showConsent() }
    }

    override fun onResume() {
        super.onResume()
        if (activity is SettingsActivity) {
            ThemeHelper.setTitleToAppCompatActivity(activity, getString(R.string.hy_sub_title))
        }
        showConsent()
    }

    private fun showConsent() {
        val prompt = sync.prompt.value ?: return
        sync.prompt.value = null
        awaitingAccount = prompt.account
        try {
            authorize.launch(IntentSenderRequest.Builder(prompt.request).build())
        } catch (_: RuntimeException) {
            awaitingAccount = null
            sync.status.value = R.string.hy_sub_auth_error
        }
    }

    private fun explain() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.hy_sub_title)
            .setMessage(R.string.hy_sub_consent)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.hy_sub_link) { _, _ ->
                try {
                    choose.launch(AccountManager.newChooseAccountIntent(null, null,
                        arrayOf("com.google"), null, null, null, null))
                } catch (_: RuntimeException) {
                    sync.status.value = R.string.hy_sub_play_services
                }
            }.show()
    }
}
