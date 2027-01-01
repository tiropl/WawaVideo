package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.text.method.PasswordTransformationMethod;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogSettingLockBinding;
import com.fongmi.android.tv.setting.SettingLock;
import com.fongmi.android.tv.utils.Notify;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class SettingLockDialog extends DialogFragment {

    public static final String REQUEST_KEY_VERIFY = "setting_lock_verify";
    public static final String REQUEST_KEY_MANAGE = "setting_lock_manage";
    public static final String RESULT_MODE = "mode";
    public static final int MODE_SETUP = 0;
    public static final int MODE_CHANGE = 1;
    public static final int MODE_VERIFY = 2;
    public static final int MODE_CLEAR = 3;

    private static final String TAG = "setting_lock_dialog";
    private static final String ARG_MODE = "arg_mode";

    private DialogSettingLockBinding binding;
    private DialogImeLayout imeLayout;
    private int mode;

    public static void setup(FragmentActivity activity) {
        showDialog(activity, MODE_SETUP);
    }

    public static void change(FragmentActivity activity) {
        showDialog(activity, MODE_CHANGE);
    }

    public static void verify(FragmentActivity activity) {
        showDialog(activity, MODE_VERIFY);
    }

    public static void clear(FragmentActivity activity) {
        showDialog(activity, MODE_CLEAR);
    }

    public static void showManage(FragmentActivity activity) {
        String[] items = {
                activity.getString(R.string.setting_lock_change),
                activity.getString(R.string.setting_lock_clear)
        };
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.setting_lock)
                .setItems(items, (dialog, which) -> {
                    if (which == 0) change(activity);
                    else clear(activity);
                })
                .show();
    }

    private static void showDialog(FragmentActivity activity, int mode) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        for (Fragment f : activity.getSupportFragmentManager().getFragments()) {
            if (f instanceof SettingLockDialog) return;
        }
        Bundle args = new Bundle();
        args.putInt(ARG_MODE, mode);
        SettingLockDialog dialog = new SettingLockDialog();
        dialog.setArguments(args);
        dialog.show(activity.getSupportFragmentManager(), TAG);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        mode = getArguments() == null ? MODE_SETUP : getArguments().getInt(ARG_MODE, MODE_SETUP);
        binding = DialogSettingLockBinding.inflate(getLayoutInflater());
        setupMode();
        setupPasswordField(binding.oldPass, binding.oldError);
        setupPasswordField(binding.newPass, binding.newError);
        setupPasswordField(binding.confirmPass, binding.confirmError);
        setupKeyboardFlow();
        binding.positive.setOnClickListener(view -> onConfirm());
        binding.negative.setOnClickListener(view -> dismiss());

        AlertDialog dialog = new MaterialAlertDialogBuilder(requireActivity())
                .setView(binding.getRoot())
                .create();
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnKeyListener(this::onDialogKey);
        return dialog;
    }

    @Override
    public void onStart() {
        super.onStart();
        Dialog dialog = getDialog();
        if (dialog == null || dialog.getWindow() == null) return;
        Window window = dialog.getWindow();
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        imeLayout = DialogImeLayout.attach(window, binding.scrollView, 0.85f);
        requestInitialFocus();
    }

    @Override
    public void onStop() {
        if (imeLayout != null) {
            imeLayout.detach();
            imeLayout = null;
        }
        super.onStop();
    }

    private void setupMode() {
        switch (mode) {
            case MODE_SETUP:
                binding.title.setText(R.string.setting_lock_set);
                binding.newGroup.setVisibility(View.VISIBLE);
                binding.confirmGroup.setVisibility(View.VISIBLE);
                binding.newPass.setHint(R.string.setting_lock_hint_new);
                binding.confirmPass.setHint(R.string.setting_lock_hint_confirm);
                break;
            case MODE_CHANGE:
                binding.title.setText(R.string.setting_lock_change);
                binding.oldGroup.setVisibility(View.VISIBLE);
                binding.newGroup.setVisibility(View.VISIBLE);
                binding.confirmGroup.setVisibility(View.VISIBLE);
                binding.oldPass.setHint(R.string.setting_lock_hint_old);
                binding.newPass.setHint(R.string.setting_lock_hint_new);
                binding.confirmPass.setHint(R.string.setting_lock_hint_confirm);
                break;
            case MODE_VERIFY:
            case MODE_CLEAR:
                binding.title.setText(R.string.setting_lock_verify);
                binding.oldGroup.setVisibility(View.VISIBLE);
                binding.oldPass.setHint(R.string.setting_lock_hint_password);
                break;
        }
    }

    private void setupPasswordField(EditText editText, TextView errorView) {
        editText.setKeyListener(DigitsKeyListener.getInstance("0123456789"));
        editText.setTransformationMethod(PasswordTransformationMethod.getInstance());
        editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (errorView.getVisibility() == View.VISIBLE) {
                    errorView.setVisibility(View.GONE);
                }
            }
        });
    }

    private void setupKeyboardFlow() {
        if (mode == MODE_SETUP) {
            binding.newPass.setImeOptions(EditorInfo.IME_ACTION_NEXT);
            binding.confirmPass.setImeOptions(EditorInfo.IME_ACTION_DONE);
            binding.newPass.setNextFocusDownId(R.id.confirmPass);
            binding.confirmPass.setNextFocusDownId(R.id.positive);
            binding.newPass.setOnEditorActionListener((v, actionId, event) -> onNext(actionId, binding.confirmPass));
            binding.confirmPass.setOnEditorActionListener((v, actionId, event) -> onDone(actionId));
        } else if (mode == MODE_CHANGE) {
            binding.oldPass.setImeOptions(EditorInfo.IME_ACTION_NEXT);
            binding.newPass.setImeOptions(EditorInfo.IME_ACTION_NEXT);
            binding.confirmPass.setImeOptions(EditorInfo.IME_ACTION_DONE);
            binding.oldPass.setNextFocusDownId(R.id.newPass);
            binding.newPass.setNextFocusDownId(R.id.confirmPass);
            binding.confirmPass.setNextFocusDownId(R.id.positive);
            binding.oldPass.setOnEditorActionListener((v, actionId, event) -> onNext(actionId, binding.newPass));
            binding.newPass.setOnEditorActionListener((v, actionId, event) -> onNext(actionId, binding.confirmPass));
            binding.confirmPass.setOnEditorActionListener((v, actionId, event) -> onDone(actionId));
        } else {
            binding.oldPass.setImeOptions(EditorInfo.IME_ACTION_DONE);
            binding.oldPass.setNextFocusDownId(R.id.positive);
            binding.oldPass.setOnEditorActionListener((v, actionId, event) -> onDone(actionId));
        }
    }

    private boolean onNext(int actionId, EditText next) {
        if (actionId == EditorInfo.IME_ACTION_NEXT) {
            next.requestFocus();
            return true;
        }
        return false;
    }

    private boolean onDone(int actionId) {
        if (actionId == EditorInfo.IME_ACTION_DONE) {
            onConfirm();
            return true;
        }
        return false;
    }

    private void requestInitialFocus() {
        EditText first = (mode == MODE_SETUP) ? binding.newPass : binding.oldPass;
        first.post(() -> {
            first.requestFocus();
            showKeyboard(first);
        });
    }

    private void onConfirm() {
        if (mode == MODE_SETUP) {
            String newPass = textOf(binding.newPass);
            String confirmPass = textOf(binding.confirmPass);
            SettingLock.ValidationResult result = SettingLock.validateSetup(newPass, confirmPass);
            TextView firstError = applyErrors(result, false);
            if (!result.isValid()) {
                scrollToView(firstError);
                return;
            }
            SettingLock.setPassword(newPass);
            Notify.show(R.string.setting_lock_toast_set);
            finishSuccess();
        } else if (mode == MODE_CHANGE) {
            String oldPass = textOf(binding.oldPass);
            String newPass = textOf(binding.newPass);
            String confirmPass = textOf(binding.confirmPass);
            SettingLock.ValidationResult result = SettingLock.validateChange(oldPass, newPass, confirmPass);
            TextView firstError = applyErrors(result, true);
            if (!result.isValid()) {
                scrollToView(firstError);
                return;
            }
            SettingLock.setPassword(newPass);
            Notify.show(R.string.setting_lock_toast_change);
            finishSuccess();
        } else {
            String input = textOf(binding.oldPass);
            if (!SettingLock.verify(input)) {
                binding.oldError.setText(R.string.setting_lock_error_wrong);
                binding.oldError.setVisibility(View.VISIBLE);
                scrollToView(binding.oldError);
                return;
            }
            if (mode == MODE_CLEAR) {
                SettingLock.clear();
                Notify.show(R.string.setting_lock_toast_clear);
            }
            finishSuccess();
        }
    }

    private TextView applyErrors(SettingLock.ValidationResult result, boolean includeOld) {
        TextView target = null;
        if (includeOld) {
            if (result.oldError) {
                binding.oldError.setText(R.string.setting_lock_error_old);
                binding.oldError.setVisibility(View.VISIBLE);
                target = binding.oldError;
            } else {
                binding.oldError.setVisibility(View.GONE);
            }
        }
        if (result.newLengthError) {
            binding.newError.setText(R.string.setting_lock_error_length);
            binding.newError.setVisibility(View.VISIBLE);
            target = binding.newError;
        } else {
            binding.newError.setVisibility(View.GONE);
        }
        if (result.confirmError) {
            binding.confirmError.setText(R.string.setting_lock_error_mismatch);
            binding.confirmError.setVisibility(View.VISIBLE);
            target = binding.confirmError;
        } else {
            binding.confirmError.setVisibility(View.GONE);
        }
        return target;
    }

    private void scrollToView(View view) {
        if (view == null || binding == null) return;
        if (imeLayout != null) imeLayout.update();
        binding.scrollView.post(() -> {
            Rect rect = new Rect();
            view.getDrawingRect(rect);
            binding.scrollView.offsetDescendantRectToMyCoords(view, rect);
            binding.scrollView.smoothScrollTo(0, rect.bottom);
        });
    }

    private boolean onDialogKey(android.content.DialogInterface dialog, int keyCode, KeyEvent event) {
        if (keyCode != KeyEvent.KEYCODE_BACK || event.getAction() != KeyEvent.ACTION_UP) return false;
        Dialog current = getDialog();
        if (current != null && current.getWindow() != null && isKeyboardVisible(current.getWindow().getDecorView())) {
            hideKeyboard(current.getWindow().getDecorView());
            return true;
        }
        return false;
    }

    private boolean isKeyboardVisible(View decor) {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(decor);
        if (insets != null && insets.isVisible(WindowInsetsCompat.Type.ime())) return true;
        Rect r = new Rect();
        decor.getWindowVisibleDisplayFrame(r);
        int screenHeight = decor.getRootView().getHeight();
        return screenHeight > 0 && (screenHeight - r.bottom) > screenHeight * 0.15;
    }

    private void showKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
    }

    private void hideKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

    private String textOf(EditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString();
    }

    private void finishSuccess() {
        Bundle result = new Bundle();
        result.putInt(RESULT_MODE, mode);
        String requestKey = mode == MODE_VERIFY ? REQUEST_KEY_VERIFY : REQUEST_KEY_MANAGE;
        getParentFragmentManager().setFragmentResult(requestKey, result);
        dismiss();
    }
}
