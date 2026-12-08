package com.liskovsoft.smartyoutubetv2.common.app.presenters.settings;
import android.content.Context;
import com.liskovsoft.sharedutils.helpers.AppInfoHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.locale.LocaleUtility;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
public class AboutSettingsPresenter extends BasePresenter<Void> {
    public AboutSettingsPresenter(Context context) { super(context); }
    public static AboutSettingsPresenter instance(Context context) { return new AboutSettingsPresenter(context); }
    public void show() {
        String title = String.format("%s %s", getContext().getString(R.string.app_name), AppInfoHelpers.getAppVersionName(getContext()));
        AppDialogPresenter presenter = AppDialogPresenter.instance(getContext());
        String country = LocaleUtility.getCurrentLocale(getContext()).getCountry();
        if (!Helpers.equalsAny(country, "RU", "UA")) {
            appendDonation(presenter);
            appendFeedback(presenter);
            appendLinks(presenter);
        }
        presenter.showDialog(title);
    }
    private void appendLinks(AppDialogPresenter presenter) {
        presenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.releases),
            option -> Utils.openLink(getContext(), Utils.toQrCodeLink(getContext().getString(R.string.releases_url)))));
        presenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.sources),
            option -> Utils.openLink(getContext(), Utils.toQrCodeLink(getContext().getString(R.string.sources_url)))));
    }
    private void appendDonation(AppDialogPresenter presenter) {
        List<OptionItem> options = new ArrayList<>();
        Map<String, String> values = Helpers.getMap(getContext(), R.array.donations);
        for (Entry<String, String> entry : values.entrySet())
            options.add(UiOptionItem.from(entry.getKey(), option -> Utils.openLink(getContext(), Utils.toQrCodeLink(entry.getValue()))));
        if (!options.isEmpty()) presenter.appendStringsCategory(getContext().getString(R.string.donation), options);
    }
    private void appendFeedback(AppDialogPresenter presenter) {
        List<OptionItem> options = new ArrayList<>();
        Map<String, String> values = Helpers.getMap(getContext(), R.array.feedback);
        for (Entry<String, String> entry : values.entrySet())
            options.add(UiOptionItem.from(entry.getKey(), option -> Utils.openLink(getContext(), Utils.toQrCodeLink(entry.getValue()))));
        if (!options.isEmpty()) presenter.appendStringsCategory(getContext().getString(R.string.feedback), options);
    }
}
