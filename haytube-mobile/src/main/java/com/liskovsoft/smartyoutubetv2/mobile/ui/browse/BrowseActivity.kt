package com.liskovsoft.smartyoutubetv2.mobile.ui.browse

import com.liskovsoft.smartyoutubetv2.mobile.update.UpdateChecker
import com.liskovsoft.smartyoutubetv2.mobile.prefs.BackupManager
import com.liskovsoft.sharedutils.helpers.MessageHelpers
import android.content.Intent
import com.liskovsoft.smartyoutubetv2.mobile.download.DownloadStore
import com.liskovsoft.smartyoutubetv2.mobile.R
import com.liskovsoft.smartyoutubetv2.mobile.prefs.FavoritesStore
import com.liskovsoft.smartyoutubetv2.mobile.channelgroups.ChannelGroupsStore
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.liskovsoft.smartyoutubetv2.common.app.models.data.BrowseSection
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsGroup
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video
import com.liskovsoft.smartyoutubetv2.common.app.models.data.VideoGroup
import com.liskovsoft.smartyoutubetv2.common.app.models.errors.ErrorFragmentData
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter
import com.liskovsoft.smartyoutubetv2.common.app.views.BrowseView
import com.liskovsoft.smartyoutubetv2.mobile.ui.base.ScreenActivity
import com.liskovsoft.smartyoutubetv2.mobile.ui.feed.FeedState
import com.liskovsoft.smartyoutubetv2.mobile.ui.theme.HayTubeTheme

/** Settings that only make sense on a TV (being casted to, display refresh rate switching) */
private val TV_ONLY_SETTINGS = setOf(
    com.liskovsoft.smartyoutubetv2.common.R.drawable.settings_cast,
    com.liskovsoft.smartyoutubetv2.common.R.drawable.settings_afr,
)

/** Content of a single section, kept while the section stays selected */
class SectionContent(val section: BrowseSection) {
    val feed = FeedState()
    /** Channels column of the "multi grid" sections (subscribed channels + their uploads) */
    val channels = FeedState()
    var selectedChannel by mutableStateOf<Video?>(null)
    var settings by mutableStateOf<List<SettingsItem>>(emptyList())
    var error by mutableStateOf<ErrorFragmentData?>(null)

    val isEmpty: Boolean get() = feed.isEmpty && channels.isEmpty && settings.isEmpty()

    fun clear() {
        feed.clear()
        channels.clear()
        selectedChannel = null
        settings = emptyList()
        error = null
    }
}

class BrowseUiState {
    val sections = mutableStateListOf<BrowseSection>()
    val contents = mutableStateMapOf<Int, SectionContent>()
    var selectedSectionId by mutableIntStateOf(-1)
    /** "More" destination is open but no secondary section has been picked yet */
    var isMoreListShown by mutableStateOf(false)
    var isLoading by mutableStateOf(false)
    /** Local sections (not provided by the presenter): favorites and downloads saved on this device */
    var localSections: List<BrowseSection> = emptyList()

    val selectedSection: BrowseSection?
        get() = sections.firstOrNull { it.id == selectedSectionId } ?: localSections.firstOrNull { it.id == selectedSectionId }

    fun contentOf(section: BrowseSection): SectionContent = contents.getOrPut(section.id) { SectionContent(section) }

    val primarySections: List<BrowseSection>
        get() {
            val primaries = PRIMARY_SECTIONS.mapNotNull { id -> sections.firstOrNull { it.id == id } }
            // Fallback when the user disabled the default ones: promote the first sections
            return primaries.ifEmpty { sections.take(3) }
        }

    val secondarySections: List<BrowseSection> get() = sections.filter { it !in primarySections } + localSections

    fun isPrimary(sectionId: Int): Boolean = primarySections.any { it.id == sectionId }
}

/**
 * Root screen. Implements the same [BrowseView] contract as the TV BrowseFragment,
 * so [BrowsePresenter] drives sections, paging, errors and settings unchanged.
 */
class BrowseActivity : ScreenActivity(), BrowseView {
    private lateinit var presenter: BrowsePresenter
    private val state = BrowseUiState()

    // Plain request codes: the androidx.fragment version used by the project rejects the codes of registerForActivityResult
    fun exportData() = startActivityForResult(
        Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
            .putExtra(Intent.EXTRA_TITLE, "haytube-backup.json"),
        REQUEST_EXPORT,
    )

    fun importData() = startActivityForResult(
        Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "application/octet-stream", "text/plain")),
        REQUEST_IMPORT,
    )

    /** Channel groups: HayTube/GrayJay JSON or a SmartTube / legacy HayTube TV backup zip */
    fun importChannelGroups() = startActivityForResult(
        Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "application/zip", "application/x-zip-compressed", "application/octet-stream", "text/plain")),
        REQUEST_IMPORT_GROUPS,
    )

    fun exportChannelGroups() = startActivityForResult(
        Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
            .putExtra(Intent.EXTRA_TITLE, "haytube-channel-groups.json"),
        REQUEST_EXPORT_GROUPS,
    )

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        UpdateChecker.onNotificationPermissionResult(this, requestCode, grantResults)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data?.takeIf { resultCode == RESULT_OK } ?: return
        when (requestCode) {
            REQUEST_EXPORT -> runCatching { BackupManager.export(this, uri) }
                .onSuccess { MessageHelpers.showMessage(this, getString(R.string.mobile_export_done)) }
                .onFailure { MessageHelpers.showMessage(this, it.message) }
            REQUEST_IMPORT -> {
                val added = runCatching { BackupManager.import(this, uri) }.getOrDefault(-1)
                MessageHelpers.showMessage(this, if (added < 0) getString(R.string.mobile_import_error) else resources.getQuantityString(R.plurals.mobile_import_done, added, added))
            }
            REQUEST_EXPORT_GROUPS -> runCatching { ChannelGroupsStore.instance(this).export(uri) }
                .onSuccess { MessageHelpers.showMessage(this, getString(R.string.mobile_export_done)) }
                .onFailure { MessageHelpers.showMessage(this, it.message) }
            REQUEST_IMPORT_GROUPS -> {
                val result = runCatching { ChannelGroupsStore.instance(this).import(uri) }.getOrNull()
                MessageHelpers.showLongMessage(this, when {
                    result == null -> getString(R.string.mobile_groups_import_error)
                    result.groups == 0 && result.channels == 0 -> getString(R.string.mobile_groups_import_nothing)
                    else -> getString(R.string.mobile_groups_import_done, result.groups, result.channels)
                })
            }
        }
    }

    fun checkForUpdates() = UpdateChecker.check(this, manual = true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        presenter = BrowsePresenter.instance(this)
        presenter.setView(this)
        state.localSections = listOf(
            BrowseSection(FavoritesStore.SECTION_ID, getString(R.string.mobile_favorites), BrowseSection.TYPE_GRID, -1),
            BrowseSection(DownloadStore.SECTION_ID, getString(R.string.mobile_downloads), BrowseSection.TYPE_GRID, -1),
            BrowseSection(ChannelGroupsStore.SECTION_ID, getString(R.string.mobile_groups), BrowseSection.TYPE_GRID, -1),
        )

        setContent {
            HayTubeTheme {
                BrowseScreen(
                    state = state,
                    presenter = presenter,
                    onSelectSection = ::openSection,
                    onShowMore = { state.isMoreListShown = true },
                )
            }
        }

        presenter.onViewInitialized()
        UpdateChecker.checkOnStart(this)
    }

    override fun onResume() {
        super.onResume()
        presenter.setView(this)
        presenter.onViewResumed()
        // Opened from the downloads notification or the floating indicator of another screen
        if (pendingSectionId != 0) {
            openSection(pendingSectionId)
            pendingSectionId = 0
        }
    }

    companion object {
        private const val REQUEST_EXPORT = 702
        private const val REQUEST_IMPORT = 703
        private const val REQUEST_EXPORT_GROUPS = 704
        private const val REQUEST_IMPORT_GROUPS = 705

        private var pendingSectionId = 0

        /** Shows the downloads management from any screen */
        fun openDownloads(context: android.content.Context) {
            pendingSectionId = DownloadStore.SECTION_ID
            com.liskovsoft.smartyoutubetv2.common.app.views.ViewManager.instance(context).startView(BrowseView::class.java)
        }

        fun requestSection(sectionId: Int) {
            pendingSectionId = sectionId
        }
    }

    override fun onPause() {
        super.onPause()
        presenter.onViewPaused()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (presenter.view === this) {
            presenter.onViewDestroyed()
        }
    }

    private fun openSection(sectionId: Int) {
        if (state.localSections.any { it.id == sectionId }) {
            // Handled locally, the presenter doesn't know this section
            state.isMoreListShown = false
            state.selectedSectionId = sectionId
            return
        }
        val section = state.sections.firstOrNull { it.id == sectionId } ?: return
        state.isMoreListShown = false
        state.selectedSectionId = sectionId
        // Fresh content on every visit (like the TV fragments that are re-created on focus)
        state.contentOf(section).clear()
        presenter.onSectionFocused(sectionId)
    }

    // BrowseView

    override fun addSection(index: Int, section: BrowseSection) {
        state.sections.removeAll { it.id == section.id }
        if (index < 0 || index > state.sections.size) state.sections.add(section) else state.sections.add(index, section)
    }

    override fun removeSection(category: BrowseSection) {
        state.sections.removeAll { it.id == category.id }
        state.contents.remove(category.id)
    }

    override fun removeAllSections() {
        state.sections.clear()
        state.contents.clear()
    }

    override fun selectSection(index: Int, focusOnContent: Boolean) {
        val section = state.sections.getOrNull(index) ?: state.sections.firstOrNull() ?: return
        openSection(section.id)
    }

    override fun updateSection(group: VideoGroup) {
        val section = group.section ?: state.selectedSection ?: return
        val content = state.contentOf(section)
        content.error = null

        when (section.type) {
            BrowseSection.TYPE_ROW -> content.feed.updateRows(group)
            BrowseSection.TYPE_MULTI_GRID -> {
                if (group.position == 0) {
                    content.channels.updateGrid(group)
                    if (content.selectedChannel == null) content.selectedChannel = group.videos?.firstOrNull()
                } else {
                    content.feed.updateGrid(group)
                }
            }
            else -> content.feed.updateGrid(group)
        }
    }

    override fun updateSection(group: SettingsGroup) {
        val section = group.category ?: state.selectedSection ?: return
        val content = state.contentOf(section)
        content.error = null
        content.settings = group.items?.filter { it.imageResId !in TV_ONLY_SETTINGS } ?: emptyList()
    }

    override fun clearSection(section: BrowseSection) {
        state.contents[section.id]?.clear()
    }

    override fun selectSectionItem(index: Int) {
        // Touch UI has no focus. Nothing to do.
    }

    override fun selectSectionItem(item: Video?) {
        // Touch UI has no focus. Nothing to do.
    }

    override fun showError(data: ErrorFragmentData) {
        val section = state.selectedSection ?: return
        val content = state.contentOf(section)
        content.clear()
        content.error = data
    }

    override fun showProgressBar(show: Boolean) {
        state.isLoading = show
    }

    override fun isProgressBarShowing(): Boolean = state.isLoading

    override fun focusOnContent() {
        // Touch UI has no focus. Nothing to do.
    }

    override fun isEmpty(): Boolean {
        val section = state.selectedSection ?: return true
        return state.contents[section.id]?.isEmpty ?: true
    }

    override fun updateBadge() {
        // No badges on the mobile navigation yet
    }
}
