package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import android.annotation.SuppressLint;
import android.content.Context;

import com.liskovsoft.googleapi.oauth2.impl.GoogleSignInService;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.rx.RxHelper;

import io.reactivex.disposables.Disposable;

public class GoogleSignInPresenter extends SignInPresenter {
    private static final String TAG = GoogleSignInPresenter.class.getSimpleName();
    @SuppressLint("StaticFieldLeak")
    private static GoogleSignInPresenter sInstance;
    private final GoogleSignInService mSignInService;
    private Disposable mSignInAction;
    private Runnable mCallback;

    private GoogleSignInPresenter(Context context) {
        super(context);
        mSignInService = GoogleSignInService.instance();
    }

    public static GoogleSignInPresenter instance(Context context) {
        if (sInstance == null) {
            sInstance = new GoogleSignInPresenter(context);
        }

        sInstance.setContext(context);

        return sInstance;
    }

    public void unhold() {
        RxHelper.disposeActions(mSignInAction);
        mSignInAction = null;
        mCallback = null;
        sInstance = null;
    }

    @Override
    public void onViewDestroyed() {
        super.onViewDestroyed();
        unhold();
    }

    @Override
    public void onViewInitialized() {
        super.onViewInitialized();
        // Dispose only the previous request. Do not dispose the request created below.
        RxHelper.disposeActions(mSignInAction);
        mSignInAction = null;
        updateUserCode();
    }

    @Override
    public void onActionClicked() {
        if (getView() != null) {
            getView().close();
        }
    }

    private void updateUserCode() {
        mSignInAction = mSignInService.signInObserve()
                .subscribe(
                        code -> {
                            if (getView() != null) {
                                String userCode = code != null ? code.getSignInCode() : null;
                                String signInUrl = code != null ? code.getSignInUrl() : null;
                                if (userCode == null || userCode.trim().isEmpty() ||
                                        signInUrl == null || signInUrl.trim().isEmpty()) {
                                    getView().showCode("Google giriş kodu alınamadı. İnternet bağlantınızı kontrol edip tekrar deneyin.", "");
                                    return;
                                }
                                getView().showCode(userCode, signInUrl);
                            }
                        },
                        error -> {
                            Log.e(TAG, "Google sign in error", error);
                            if (getView() != null) {
                                String message = error.getLocalizedMessage();
                                getView().showCode(message != null && !message.trim().isEmpty() ?
                                        message : "Google ile giriş başlatılamadı. İnternet bağlantınızı kontrol edip tekrar deneyin.", "");
                            }
                        },
                        () -> {
                            // Capture and clear the callback BEFORE closing the view.
                            // Closing can synchronously trigger onViewDestroyed(), which clears fields.
                            Runnable callback = mCallback;
                            mCallback = null;
                            if (getView() != null) {
                                getView().close();
                            }
                            if (callback != null) {
                                callback.run();
                            }
                        }
                );
    }

    @Override
    public void start() {
        // The SignInView may initialize synchronously and create a new request.
        // Dispose the old request BEFORE opening the view, never after it.
        RxHelper.disposeActions(mSignInAction);
        mSignInAction = null;
        mCallback = null;
        super.start();
    }

    public void start(Runnable onSuccess) {
        // Set the callback before opening the view because initialization can be synchronous.
        RxHelper.disposeActions(mSignInAction);
        mSignInAction = null;
        mCallback = onSuccess;
        super.start();
    }
}
