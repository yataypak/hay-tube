package com.liskovsoft.smartyoutubetv2.common.app.presenters.settings;
import android.content.Context;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
public class AboutSimpleSettingsPresenter extends BasePresenter<Void> {
    public AboutSimpleSettingsPresenter(Context context) { super(context); }
    public static AboutSimpleSettingsPresenter instance(Context context) { return new AboutSimpleSettingsPresenter(context); }
    public void show() {
        AppDialogPresenter presenter = AppDialogPresenter.instance(getContext());
        presenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.sources),
            option -> Utils.openLink(getContext(), Utils.toQrCodeLink(getContext().getString(R.string.sources_url)))));
        presenter.showDialog(getContext().getString(R.string.dialog_about));
    }
}
