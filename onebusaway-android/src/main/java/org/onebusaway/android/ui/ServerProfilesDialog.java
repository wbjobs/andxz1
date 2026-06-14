package org.onebusaway.android.ui;

import android.app.Dialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.onebusaway.android.R;
import org.onebusaway.android.app.Application;
import org.onebusaway.android.io.elements.ServerProfile;
import org.onebusaway.android.util.ServerProfileManager;

import java.util.List;

/**
 * Dialog for managing server profiles — list, activate, save, import, delete.
 */
public class ServerProfilesDialog extends DialogFragment {

    private static final String TAG = "ServerProfilesDialog";

    public interface OnProfileChangedListener {
        void onProfileActivated();
    }

    private OnProfileChangedListener mListener;

    public void setOnProfileChangedListener(OnProfileChangedListener listener) {
        mListener = listener;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        return buildMainDialog();
    }

    private AlertDialog buildMainDialog() {
        List<ServerProfile> profiles = ServerProfileManager.getProfiles(requireContext());
        String activeProfileName = ServerProfileManager.getActiveProfileName(requireContext());

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext());
        builder.setTitle(R.string.server_profiles_dialog_title);

        if (profiles.isEmpty()) {
            builder.setMessage(R.string.server_profiles_empty);
        } else {
            // Build display names with active indicator
            String[] displayNames = new String[profiles.size()];
            for (int i = 0; i < profiles.size(); i++) {
                ServerProfile p = profiles.get(i);
                String name = p.getName();
                if (name.equals(activeProfileName)) {
                    name += getString(R.string.server_profiles_active_indicator);
                }
                displayNames[i] = name;
            }

            builder.setItems(displayNames, (dialog, which) -> {
                showProfileActionsDialog(profiles.get(which), which);
            });
        }

        builder.setNeutralButton(R.string.server_profiles_save_current, (dialog, which) -> {
            showSaveCurrentDialog();
        });

        builder.setNegativeButton(R.string.server_profiles_import_region, (dialog, which) -> {
            showImportFromRegionDialog();
        });

        builder.setPositiveButton(android.R.string.ok, null);

        return builder.create();
    }

    private void showProfileActionsDialog(ServerProfile profile, int index) {
        String[] actions = {
                getString(R.string.server_profiles_action_activate),
                getString(R.string.server_profiles_action_delete)
        };
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(profile.getName())
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        confirmActivateProfile(profile);
                    } else if (which == 1) {
                        confirmDeleteProfile(profile, index);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void confirmActivateProfile(ServerProfile profile) {
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(getString(R.string.server_profiles_activate_confirm, profile.getName()))
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    ServerProfileManager.activateProfile(requireContext(), profile);
                    Toast.makeText(requireContext(),
                            getString(R.string.server_profiles_activated, profile.getName()),
                            Toast.LENGTH_SHORT).show();
                    if (mListener != null) {
                        mListener.onProfileActivated();
                    }
                    dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void confirmDeleteProfile(ServerProfile profile, int index) {
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(getString(R.string.server_profiles_delete_confirm, profile.getName()))
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    ServerProfileManager.deleteProfile(requireContext(), index);
                    Toast.makeText(requireContext(),
                            R.string.server_profiles_deleted,
                            Toast.LENGTH_SHORT).show();
                    // Refresh the main dialog
                    dismiss();
                    new ServerProfilesDialog().show(getParentFragmentManager(), TAG);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showSaveCurrentDialog() {
        String currentObaUrl = Application.get().getCustomApiUrl();
        String currentOtpUrl = Application.get().getCustomOtpApiUrl();

        if (TextUtils.isEmpty(currentObaUrl) && TextUtils.isEmpty(currentOtpUrl)) {
            Toast.makeText(requireContext(),
                    R.string.server_profiles_save_blank_urls,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        EditText editText = new EditText(requireContext());
        editText.setHint(R.string.server_profiles_enter_name);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.server_profiles_save_current)
                .setView(editText)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String name = editText.getText().toString().trim();
                    if (TextUtils.isEmpty(name)) {
                        return;
                    }
                    if (ServerProfileManager.profileExists(requireContext(), name)) {
                        Toast.makeText(requireContext(),
                                R.string.server_profiles_name_exists,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    ServerProfile profile = new ServerProfile(name, currentObaUrl, currentOtpUrl);
                    if (ServerProfileManager.addProfile(requireContext(), profile)) {
                        Toast.makeText(requireContext(),
                                R.string.server_profiles_saved,
                                Toast.LENGTH_SHORT).show();
                        dismiss();
                        new ServerProfilesDialog().show(getParentFragmentManager(), TAG);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showImportFromRegionDialog() {
        if (Application.get().getCurrentRegion() == null) {
            Toast.makeText(requireContext(),
                    R.string.server_profiles_import_no_region,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        String regionName = Application.get().getCurrentRegion().getName();
        EditText editText = new EditText(requireContext());
        editText.setHint(R.string.server_profiles_enter_name);
        editText.setText(regionName);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.server_profiles_import_region)
                .setView(editText)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String name = editText.getText().toString().trim();
                    if (TextUtils.isEmpty(name)) {
                        return;
                    }
                    if (ServerProfileManager.profileExists(requireContext(), name)) {
                        Toast.makeText(requireContext(),
                                R.string.server_profiles_name_exists,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (ServerProfileManager.importFromCurrentRegion(requireContext(), name)) {
                        Toast.makeText(requireContext(),
                                getString(R.string.server_profiles_imported, regionName),
                                Toast.LENGTH_SHORT).show();
                        dismiss();
                        new ServerProfilesDialog().show(getParentFragmentManager(), TAG);
                    } else {
                        Toast.makeText(requireContext(),
                                R.string.server_profiles_import_no_region,
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
