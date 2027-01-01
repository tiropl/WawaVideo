package com.fongmi.android.tv.ui.activity;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.BuiltinConfig;
import com.fongmi.android.tv.api.config.LiveConfig;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.api.config.WallConfig;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.databinding.ActivitySettingBinding;
import com.fongmi.android.tv.event.ConfigEvent;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.impl.ConfigListener;
import com.fongmi.android.tv.impl.SiteListener;
import com.fongmi.android.tv.setting.PersonalSetting;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.setting.SettingLock;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.ui.dialog.ConfigDialog;
import com.fongmi.android.tv.ui.dialog.HistoryDialog;
import com.fongmi.android.tv.ui.dialog.SettingLockDialog;
import com.fongmi.android.tv.ui.dialog.SiteDialog;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PermissionUtil;
import com.fongmi.android.tv.utils.ResUtil;

import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

public class SettingActivity extends BaseActivity implements ConfigListener, SiteListener {

    private ActivitySettingBinding mBinding;
    private String[] size;

    public static void start(Activity activity) {
        activity.startActivity(new Intent(activity, SettingActivity.class));
    }

    @Override
    protected ViewBinding getBinding() {
        return mBinding = ActivitySettingBinding.inflate(getLayoutInflater());
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        mBinding.vod.setClickable(false);
        mBinding.vod.setLongClickable(false);
        mBinding.vod.setFocusable(false);
        mBinding.vod.setFocusableInTouchMode(false);
        mBinding.liveRow.setVisibility(View.GONE);
        mBinding.vodUrl.setText(BuiltinConfig.getVodDisplayName());
        mBinding.wallUrl.setText(WallConfig.getDesc());
        applyPersonalSettings(true);
        getSupportFragmentManager().setFragmentResultListener(SettingLockDialog.REQUEST_KEY_MANAGE, this, (requestKey, result) -> setLockText());
        setSizeText();
        setLockText();
    }

    private void applyPersonalSettings(boolean requestInitialFocus) {
        boolean allowManualChange = PersonalSetting.isManualChange();
        mBinding.vodHome.setVisibility(allowManualChange ? View.VISIBLE : View.GONE);
        mBinding.wall.setNextFocusUpId(allowManualChange ? R.id.vodHome : R.id.vodHistory);
        if (requestInitialFocus) {
            if (allowManualChange) mBinding.vodHome.requestFocus();
            else mBinding.personal.requestFocus();
        } else if (!allowManualChange && mBinding.vodHome.hasFocus()) {
            mBinding.personal.requestFocus();
        }
    }

    private void setSizeText() {
        mBinding.sizeText.setText((size = ResUtil.getStringArray(R.array.select_size))[PlayerSetting.getSize()]);
    }

    private void setLockText() {
        mBinding.passwordLockText.setText(Setting.getSwitch(SettingLock.isEnabled()));
    }

    @Override
    protected void initEvent() {
        mBinding.wall.setOnClickListener(this::onWall);
        mBinding.size.setOnClickListener(this::setSize);
        mBinding.passwordLock.setOnClickListener(this::onPasswordLock);
        mBinding.more.setOnClickListener(view -> SettingMoreActivity.start(this));
        mBinding.personal.setOnClickListener(view -> SettingPersonalActivity.start(this));
        mBinding.player.setOnClickListener(this::onPlayer);
        mBinding.vodHome.setOnClickListener(this::onVodHome);
        mBinding.wall.setOnLongClickListener(this::onWallEdit);
        mBinding.vodHistory.setOnClickListener(this::onVodHistory);
        mBinding.wallDefault.setOnClickListener(this::setWallDefault);
        mBinding.wallRefresh.setOnClickListener(this::setWallRefresh);
        mBinding.wallRefresh.setOnLongClickListener(this::onWallHistory);
    }

    @Override
    public void setConfig(Config config) {
        if (config.getUrl().startsWith("file")) PermissionUtil.requestFile(this, allGranted -> load(config));
        else load(config);
    }

    private void load(Config config) {
        switch (config.getType()) {
            case 0:
                VodConfig.load(config, getCallback());
                break;
            case 1:
                LiveConfig.load(config, getCallback());
                break;
            case 2:
                Setting.putWall(0);
                WallConfig.load(config, getCallback());
                break;
        }
    }

    private Callback getCallback() {
        return new Callback() {
            @Override
            public void start() {
                Notify.progress(getActivity());
            }

            @Override
            public void success() {
                Notify.dismiss();
            }

            @Override
            public void error(String msg) {
                Notify.dismiss();
                Notify.show(msg);
            }
        };
    }

    @Override
    public void setSite(Site item) {
        VodConfig.get().setHome(item);
        mBinding.vodUrl.setText(BuiltinConfig.getVodDisplayName());
    }

    private void onWall(View view) {
        ConfigDialog.create().wall().show(this);
    }

    private boolean onWallEdit(View view) {
        ConfigDialog.create().wall().edit().show(this);
        return true;
    }

    private void onVodHome(View view) {
        if (!PersonalSetting.isManualChange()) return;
        SiteDialog.create().action().show(this);
    }

    private void onVodHistory(View view) {
        HistoryDialog.create().vod().readOnly().show(this);
    }

    private void onPlayer(View view) {
        SettingPlayerActivity.start(this);
    }

    private void setWallDefault(View view) {
        Setting.putWall(Setting.getWall() == 4 ? 1 : Setting.getWall() + 1);
        Setting.putWallType(0);
        ConfigEvent.wall();
    }

    private void setWallRefresh(View view) {
        Setting.putWall(0);
        WallConfig.get().load(getCallback());
    }

    private boolean onWallHistory(View view) {
        HistoryDialog.create().wall().show(this);
        return true;
    }

    private void setSize(View view) {
        int index = (PlayerSetting.getSize() + 1) % size.length;
        mBinding.sizeText.setText(size[index]);
        PlayerSetting.putSize(index);
        RefreshEvent.size();
    }

    private void onPasswordLock(View view) {
        if (SettingLock.isEnabled()) SettingLockDialog.showManage(this);
        else SettingLockDialog.setup(this);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onConfigEvent(ConfigEvent event) {
        if (event.type() != ConfigEvent.Type.COMMON && event.type() != ConfigEvent.Type.VOD) return;
        mBinding.vodUrl.setText(BuiltinConfig.getVodDisplayName());
        mBinding.wallUrl.setText(WallConfig.getDesc());
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onRefreshEvent(RefreshEvent event) {
        if (event.getType() == RefreshEvent.Type.HOME) mBinding.vodUrl.setText(BuiltinConfig.getVodDisplayName());
        else if (event.getType() == RefreshEvent.Type.PERSONAL) applyPersonalSettings(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        mBinding.vodUrl.setText(BuiltinConfig.getVodDisplayName());
        mBinding.wallUrl.setText(WallConfig.getDesc());
        applyPersonalSettings(false);
        setSizeText();
        setLockText();
    }
}
