package com.liskovsoft.smartyoutubetv2.common.app.presenters.settings;
import android.content.Context;
import com.liskovsoft.appupdatechecker2.AppUpdateChecker;
import com.liskovsoft.sharedutils.helpers.AppInfoHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.AppUpdatePresenter;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import java.util.ArrayList;
import java.util.List;
public class UpdateCenterSettingsPresenter extends BasePresenter<Void> {
    private final AppUpdateChecker checker;
    public UpdateCenterSettingsPresenter(Context context) { super(context); checker = new AppUpdateChecker(getContext(), null); }
    public static UpdateCenterSettingsPresenter instance(Context context) { return new UpdateCenterSettingsPresenter(context); }
    public void show() {
        Context context = getContext();
        if (context == null) return;
        AppDialogPresenter presenter = AppDialogPresenter.instance(context);
        String version = AppInfoHelpers.getAppVersionName(context);
        List<OptionItem> installed = new ArrayList<>();
        installed.add(UiOptionItem.from(context.getString(R.string.update_center_installed_version, version)));
        installed.add(UiOptionItem.from(context.getString(R.string.update_center_platform)));
        presenter.appendStringsCategory(context.getString(R.string.update_center_status), installed);
        appendAutomaticUpdates(presenter);
        presenter.appendSingleButton(UiOptionItem.from(context.getString(R.string.update_center_check_now),
            option -> AppUpdatePresenter.instance(context).start(true)));
        List<String> changes = GeneralData.instance(context).getChangelog();
        if (changes != null && !changes.isEmpty()) {
            List<OptionItem> notes = new ArrayList<>();
            for (String change : changes) notes.add(UiOptionItem.from(change));
            presenter.appendStringsCategory(context.getString(R.string.update_center_last_changes), notes);
        }
        presenter.appendSingleButton(UiOptionItem.from(context.getString(R.string.update_center_releases),
            option -> Utils.openLink(context, Utils.toQrCodeLink(context.getString(R.string.releases_url)))));
        presenter.showDialog(context.getString(R.string.update_center_title));
    }
    private void appendAutomaticUpdates(AppDialogPresenter presenter) {
        GeneralData data = GeneralData.instance(getContext());
        List<OptionItem> items = new ArrayList<>();
        items.add(UiOptionItem.from(getContext().getString(R.string.update_center_auto_off),
            option -> checker.setUpdateCheckEnabled(false), !checker.isUpdateCheckEnabled()));
        items.add(UiOptionItem.from(getContext().getString(R.string.update_center_auto_on),
            option -> { checker.setUpdateCheckEnabled(true); data.setOldUpdateNotificationsEnabled(false); },
            checker.isUpdateCheckEnabled() && !data.isOldUpdateNotificationsEnabled()));
        items.add(UiOptionItem.from(getContext().getString(R.string.update_center_auto_notify),
            option -> { checker.setUpdateCheckEnabled(true); data.setOldUpdateNotificationsEnabled(true); },
            checker.isUpdateCheckEnabled() && data.isOldUpdateNotificationsEnabled()));
        presenter.appendRadioCategory(getContext().getString(R.string.update_center_auto_title), items);
    }
}
