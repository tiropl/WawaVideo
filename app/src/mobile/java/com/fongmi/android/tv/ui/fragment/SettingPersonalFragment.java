package com.fongmi.android.tv.ui.fragment;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.FragmentSettingPersonalBinding;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.setting.PersonalSetting;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.ui.base.BaseFragment;
import com.fongmi.android.tv.utils.Notify;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class SettingPersonalFragment extends BaseFragment {

    private FragmentSettingPersonalBinding mBinding;

    public static SettingPersonalFragment newInstance() {
        return new SettingPersonalFragment();
    }

    @Override
    protected ViewBinding getBinding(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        return mBinding = FragmentSettingPersonalBinding.inflate(inflater, container, false);
    }

    @Override
    protected void initView() {
        setSwitchText();
    }

    private void setSwitchText() {
        mBinding.manualChangeText.setText(Setting.getSwitch(PersonalSetting.isManualChange()));
        mBinding.externalResourceText.setText(Setting.getSwitch(PersonalSetting.isExternalResource()));
    }

    @Override
    protected void initEvent() {
        mBinding.homeMenu.setOnClickListener(this::onHomeMenu);
        mBinding.playMenu.setOnClickListener(this::onPlayMenu);
        mBinding.manualChange.setOnClickListener(this::onManualChange);
        mBinding.externalResource.setOnClickListener(this::onExternalResource);
    }

    private void onHomeMenu(View view) {
        int[] flags = PersonalSetting.HOME_MENU_FLAGS_MOBILE;
        CharSequence[] labels = {
                getString(R.string.nav_live),
                getString(R.string.menu_search),
                getString(R.string.personal_home_keep),
                getString(R.string.app_history)
        };
        boolean[] checked = new boolean[flags.length];
        for (int i = 0; i < flags.length; i++) checked[i] = PersonalSetting.isHomeMenuEnabled(flags[i]);
        new MaterialAlertDialogBuilder(requireActivity())
                .setTitle(R.string.personal_home_menu)
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
                    int mask = PersonalSetting.mergeHomeMenuMask(PersonalSetting.getHomeMenuMask(), flags, checked);
                    PersonalSetting.putHomeMenuMask(mask);
                    RefreshEvent.personal();
                    Notify.show(R.string.personal_home_menu_updated);
                })
                .setNegativeButton(R.string.dialog_negative, null)
                .show();
    }

    private void onPlayMenu(View view) {
        int[] flags = PersonalSetting.PLAY_MENU_FLAGS;
        CharSequence[] labels = {
                getString(R.string.play_reset),
                getString(R.string.play_replay),
                getString(R.string.play_repeat),
                getString(R.string.play_speed),
                getString(R.string.personal_scale_option),
                getString(R.string.play_track_text),
                getString(R.string.play_track_audio),
                getString(R.string.play_track_video),
                getString(R.string.play_op),
                getString(R.string.play_ed)
        };
        boolean[] checked = new boolean[flags.length];
        for (int i = 0; i < flags.length; i++) checked[i] = PersonalSetting.isPlayMenuEnabled(flags[i]);
        new MaterialAlertDialogBuilder(requireActivity())
                .setTitle(R.string.personal_play_menu)
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton(R.string.dialog_positive, (dialog, which) -> {
                    int mask = 0;
                    for (int i = 0; i < flags.length; i++) if (checked[i]) mask |= flags[i];
                    PersonalSetting.putPlayMenuMask(mask);
                    RefreshEvent.personal();
                    Notify.show(R.string.personal_play_menu_updated);
                })
                .setNegativeButton(R.string.dialog_negative, null)
                .show();
    }

    private void onManualChange(View view) {
        boolean allow = !PersonalSetting.isManualChange();
        PersonalSetting.putManualChange(allow);
        mBinding.manualChangeText.setText(Setting.getSwitch(allow));
        RefreshEvent.personal();
        Notify.show(allow ? R.string.personal_manual_change_on : R.string.personal_manual_change_off);
    }

    private void onExternalResource(View view) {
        boolean allow = !PersonalSetting.isExternalResource();
        PersonalSetting.putExternalResource(allow);
        mBinding.externalResourceText.setText(Setting.getSwitch(allow));
        RefreshEvent.personal();
        Notify.show(allow ? R.string.personal_external_resource_on : R.string.personal_external_resource_off);
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        if (hidden) return;
        setSwitchText();
    }
}
