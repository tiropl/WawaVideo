package com.fongmi.android.tv.ui.fragment;

import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.BuiltinConfig;
import com.fongmi.android.tv.api.config.LiveConfig;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.api.config.WallConfig;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.databinding.FragmentSettingBinding;
import com.fongmi.android.tv.event.ConfigEvent;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.impl.ConfigListener;
import com.fongmi.android.tv.impl.SiteListener;
import com.fongmi.android.tv.setting.PersonalSetting;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.setting.SettingLock;
import com.fongmi.android.tv.ui.activity.HomeActivity;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.ui.dialog.ConfigDialog;
import com.fongmi.android.tv.ui.dialog.DeviceConnectDialog;
import com.fongmi.android.tv.ui.dialog.HistoryDialog;
import com.fongmi.android.tv.ui.dialog.SettingLockDialog;
import com.fongmi.android.tv.ui.dialog.SiteDialog;
import com.fongmi.android.tv.ui.dialog.ThemeDialog;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.PermissionUtil;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

public class SettingFragment extends BaseFragment implements ConfigListener, SiteListener, ThemeDialog.Listener {

    private FragmentSettingBinding mBinding;
    private String[] size;

    public static SettingFragment newInstance() {
        return new SettingFragment();
    }

    private String getThemeText() {
        int color = Setting.getThemeColor();
        if (color == -1) return getString(R.string.setting_off);
        return getString(color == 0 ? R.string.setting_auto : R.string.setting_custom);
    }

    private HomeActivity getRoot() {
        return (HomeActivity) requireActivity();
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return mBinding = FragmentSettingBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        EventBus.getDefault().register(this);
        getParentFragmentManager().setFragmentResultListener(SettingLockDialog.REQUEST_KEY_MANAGE, getViewLifecycleOwner(), (requestKey, result) -> setOtherText());
        mBinding.vod.setClickable(false);
        mBinding.vod.setLongClickable(false);
        mBinding.liveRow.setVisibility(View.GONE);
        mBinding.vodUrl.setText(BuiltinConfig.getVodDisplayName());
        mBinding.wallUrl.setText(WallConfig.getDesc());
        applyPersonalSettings();
        setOtherText();
    }

    private void applyPersonalSettings() {
        mBinding.vodHome.setVisibility(PersonalSetting.isManualChange() ? View.VISIBLE : View.GONE);
    }

    private void setOtherText() {
        mBinding.themeColorText.setText(getThemeText());
        mBinding.sizeText.setText((size = ResUtil.getStringArray(R.array.select_size))[PlayerSetting.getSize()]);
        mBinding.passwordLockText.setText(Setting.getSwitch(SettingLock.isEnabled()));
    }

    @Override
    protected void initEvent() {
        mBinding.wall.setOnClickListener(this::onWall);
        mBinding.size.setOnClickListener(this::setSize);
        mBinding.passwordLock.setOnClickListener(this::onPasswordLock);
        mBinding.more.setOnClickListener(this::onMore);
        mBinding.personal.setOnClickListener(this::onPersonal);
        mBinding.player.setOnClickListener(this::onPlayer);
        mBinding.vodHome.setOnClickListener(this::onVodHome);
        mBinding.wall.setOnLongClickListener(this::onWallEdit);
        mBinding.vodHistory.setOnClickListener(this::onVodHistory);
        mBinding.themeColor.setOnClickListener(this::onThemeColor);
        mBinding.wallDefault.setOnClickListener(this::setWallDefault);
        mBinding.wallRefresh.setOnClickListener(this::setWallRefresh);
        mBinding.wallRefresh.setOnLongClickListener(this::onWallHistory);
        mBinding.settingToolbar.setOnMenuItemClickListener(this::onMenuItemClick);
    }

    private boolean onMenuItemClick(MenuItem item) {
        if (item.getItemId() != R.id.deviceConnect) return false;
        DeviceConnectDialog.show(requireActivity());
        return true;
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
                Notify.progress(requireActivity());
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

    @Override
    public void setTheme(int color) {
        Setting.putThemeColor(color);
        RefreshEvent.theme();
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
        SiteDialog.create().search().change().show(this);
    }

    private void onVodHistory(View view) {
        HistoryDialog.create().vod().readOnly().show(this);
    }

    private void onPersonal(View view) {
        getRoot().change(10);
    }

    private void onPlayer(View view) {
        getRoot().change(2);
    }

    private void onMore(View view) {
        getRoot().change(9);
    }

    private void onPasswordLock(View view) {
        if (SettingLock.isEnabled()) SettingLockDialog.showManage(requireActivity());
        else SettingLockDialog.setup(requireActivity());
    }

    private void onThemeColor(View view) {
        ThemeDialog.show(this);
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
        new MaterialAlertDialogBuilder(requireActivity()).setTitle(R.string.setting_size).setNegativeButton(R.string.dialog_negative, null).setSingleChoiceItems(size, PlayerSetting.getSize(), (dialog, which) -> {
            mBinding.sizeText.setText(size[which]);
            PlayerSetting.putSize(which);
            RefreshEvent.size();
            dialog.dismiss();
        }).show();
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
        else if (event.getType() == RefreshEvent.Type.PERSONAL) applyPersonalSettings();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        if (hidden) return;
        mBinding.vodUrl.setText(BuiltinConfig.getVodDisplayName());
        mBinding.wallUrl.setText(WallConfig.getDesc());
        applyPersonalSettings();
        setOtherText();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        EventBus.getDefault().unregister(this);
    }
}
