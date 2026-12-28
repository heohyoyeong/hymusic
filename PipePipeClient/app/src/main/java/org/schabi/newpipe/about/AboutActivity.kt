package org.schabi.newpipe.about

import android.os.Bundle
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import org.schabi.newpipe.BuildConfig
import org.schabi.newpipe.R
import org.schabi.newpipe.databinding.ActivityAboutBinding
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.ThemeHelper

class AboutActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        Localization.assureCorrectAppLanguage(this)
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)
        val view = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(view.root)
        setSupportActionBar(view.aboutToolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            setTitle(R.string.hy_licenses)
        }
        view.hyVersion.text = getString(R.string.app_name) + " " + BuildConfig.VERSION_NAME
        view.hyLicenseText.text = resources.openRawResource(R.raw.hy_gpl).bufferedReader().use {
            it.readText()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId != android.R.id.home) return super.onOptionsItemSelected(item)
        finish()
        return true
    }
}
