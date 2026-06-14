/*
 * Copyright (C) 2017 Rodrigo Carvalho (carvalhorr@gmail.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.onebusaway.android.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.preference.PreferenceManager;
import android.widget.TextView;

import org.jetbrains.annotations.NotNull;
import org.onebusaway.android.R;
import org.onebusaway.android.map.LayerInfo;
import org.onebusaway.android.util.LayerUtils;

import java.util.ArrayList;
import java.util.List;

import uk.co.markormesher.android_fab.SpeedDialMenuAdapter;
import uk.co.markormesher.android_fab.SpeedDialMenuItem;

/**
 * Control the display of the available layers options in a speed dial when the layers Floating
 * Action Button is clicked.
 *
 * The set of layers is driven entirely by {@link LayerUtils#getAvailableLayers()} and each layer's
 * visibility is read from / written to shared preferences. This keeps the adapter agnostic of any
 * particular layer (so new layers can be added in {@link LayerUtils}) and makes the displayed state
 * survive activity recreation, since it is always derived from persisted preferences.
 */
public class LayersSpeedDialAdapter extends SpeedDialMenuAdapter {

    private final Context context;

    /**
     * Listeners called when a layer option is activated/deactivated. It supports multiple:
     * currently one listener adds/removes the layer on the map and another updates the speed dial
     * menu state.
     */
    private final List<LayerActivationListener> layerActivationListeners = new ArrayList<>();

    public LayersSpeedDialAdapter(Context context) {
        this.context = context;
    }

    public void addLayerActivationListener(LayerActivationListener listener) {
        layerActivationListeners.add(listener);
    }

    /**
     * @return the layers to display right now, in speed-dial order. Recomputed on demand so that
     * layers becoming (un)available at runtime (e.g. bikeshare after region load) are reflected the
     * next time the menu is (re)built.
     */
    private List<LayerInfo> currentLayers() {
        return LayerUtils.getAvailableLayers();
    }

    @Override
    public int getCount() {
        return currentLayers().size();
    }

    /**
     * Gets the menu item to display at the specified position in the range 0 to `getCount() - 1`.
     * See `SpeedDialMenuItem` for more details.
     * Note: positions start at zero closest to the FAB and increase for items further away.
     * @return the menu item to display at the specified position
     */
    @Override
    public SpeedDialMenuItem getMenuItem(Context context, int position) {
        LayerInfo layer = currentLayers().get(position);
        return new SpeedDialMenuItem(context, layer.getIconDrawableId(), layer.getLayerlabel());
    }

    /**
     * Apply formatting to the `TextView` used for the label of the menu item at the given position.
     * Note: positions start at zero closest to the FAB and increase for items further away.
     *
     * @param context
     * @param position
     * @param label
     */
    @SuppressWarnings("deprecation")
    @Override
    public void onPrepareItemLabel(@NotNull Context context, int position, @NotNull TextView label) {
        LayerInfo layer = currentLayers().get(position);

        // Set a solid background for the speed dial item label so you can see the text over the map
        label.setText(layer.getLayerlabel());
        label.setTextColor(Color.WHITE);
        int labelDrawableId;
        if (LayerUtils.isLayerVisible(layer)) {
            labelDrawableId = layer.getLabelBackgroundDrawableId();
        } else {
            labelDrawableId = R.drawable.speed_dial_disabled_item_label;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            label.setBackground(context.getResources().getDrawable(labelDrawableId));
        } else {
            label.setBackgroundDrawable(context.getResources().getDrawable(labelDrawableId));
        }
    }

    /**
     * Handler for click events on menu items.
     * The position passed corresponds to positions passed to `getMenuItem()`.
     * @return `true` to close the menu after the click; `false` to leave it open
     */
    @Override
    public boolean onMenuItemClick(int position) {
        List<LayerInfo> layers = currentLayers();
        if (position < layers.size()) {
            LayerInfo layer = layers.get(position);
            boolean newState = !LayerUtils.isLayerVisible(layer);

            // Persist first so any listener that reads the preference observes the new state.
            persistSelection(layer, newState);

            for (LayerActivationListener listener : layerActivationListeners) {
                if (listener != null) {
                    if (newState) {
                        listener.onActivateLayer(layer);
                    } else {
                        listener.onDeactivateLayer(layer);
                    }
                }
            }
            return false;
        } else {
            return super.onMenuItemClick(position);
        }
    }

    /**
     * Store the layer activation state in the default shared preferences.
     *
     * @param layer the layer whose state changed
     * @param visible the new visibility state to persist
     */
    private void persistSelection(LayerInfo layer, boolean visible) {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(context);
        sp.edit().putBoolean(layer.getSharedPreferenceKey(), visible).apply();
    }

    @SuppressWarnings("deprecation")
    @Override
    public int getBackgroundColour(int position) {
        LayerInfo layer = currentLayers().get(position);
        int activatedColor = layer.getLayerColor();
        int deactivatedColor = context.getResources().getColor(R.color.layer_disabled);
        return LayerUtils.isLayerVisible(layer) ? activatedColor : deactivatedColor;
    }

    @Override
    public float fabRotationDegrees() {
        return 45.0f;
    }

    /**
     * Interface that any class wishing to respond to layer activation/deactivation must implement.
     */
    public interface LayerActivationListener {
        void onActivateLayer(LayerInfo layer);
        void onDeactivateLayer(LayerInfo layer);
    }
}
