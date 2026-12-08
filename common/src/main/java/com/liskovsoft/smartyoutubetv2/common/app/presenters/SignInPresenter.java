package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.annotation.SuppressLint;
import android.content.Context;

import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.views.SignInView;

public class SignInPresenter extends BasePresenter<SignInView> {
    private static final String TAG = SignInPresenter.class.getSimpleName();
    @SuppressLint("StaticFieldLeak")
    private static SignInPresenter sInstance;
    private SignInPresenter mPresenter;
    private boolean mIsWaiting;

    protected SignInPresenter(Context context) {
        super(context);
    }

    public static SignInPresenter instance(Context context) {
        if (sInstance == null) {
            sInstance = new SignInPresenter(context);
        }

        sInstance.setContext(context);

        return sInstance;
    }

    public void unhold() {
        sInstance = null;
    }

    @Override
    public void onViewDestroyed() {
        // The visible Activity is attached to the provider presenter as well as
        // this routing presenter. Tear down that provider first so its Rx
        // request cannot outlive the sign-in screen or keep a stale view.
        if (mPresenter != null) {
            mPresenter.onViewDestroyed();
            mPresenter = null;
        }
        super.onViewDestroyed();
        unhold();
    }

    @Override
    public void onViewInitialized() {
        if (this.getClass() != SignInPresenter.class) {
            doWait(false);
            return;
        }

        if (YTSignInPresenter.instance(getContext()).isWaiting()) {
            mPresenter = YTSignInPresenter.instance(getContext());
        } else if (GoogleSignInPresenter.instance(getContext()).isWaiting()) {
            mPresenter = GoogleSignInPresenter.instance(getContext());
        }

        if (mPresenter == null) {
            mPresenter = YTSignInPresenter.instance(getContext());
        }

        mPresenter.setView(getView());
        mPresenter.onViewInitialized();
    }

    public void onActionClicked() {
        if (mPresenter != null) {
            mPresenter.onActionClicked();
        }
    }

    /** Restart the current provider request without reopening the Activity. */
    public void retry() {
        if (mPresenter != null) {
            mPresenter.onViewInitialized();
        }
    }

    private void doWait(boolean doWait) {
        mIsWaiting = doWait;
    }

    protected final boolean isWaiting() {
        return mIsWaiting;
    }

    public void start() {
        // Mark the selected provider before opening SignInView. The view can be
        // initialized synchronously by the view manager and must see this flag.
        doWait(true);
        mPresenter = null;
        getViewManager().startView(SignInView.class);
    }
}
