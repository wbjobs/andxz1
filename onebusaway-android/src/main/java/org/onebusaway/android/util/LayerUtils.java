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
package org.onebusaway.android.util;

import android.os.Build;

import org.onebusaway.android.R;
import org.onebusaway.android.app.Application;
import org.onebusaway.android.map.LayerInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Utility methods related to map layers. Holds the registry of available layers shown in the
 * layers speed dial, and helpers for reading/persisting their visibility.
 *
 * Created by carvalhorr on 7/21/17.
 */

public class LayerUtils {

    /**
     * Stable, non-localized layer ids. Used to dispatch layer activation/deactivation; never key
     * off the (localized) layer label.
     */
    public static final String LAYER_ID_BIKESHARE = "bikeshare";

    public static final String LAYER_ID_VEHICLES = "vehicles";

    /**
     * Information necessary to create the bikeshare option on the Layers speed dial.
     */
    public static final LayerInfo bikeshareLayerInfo = new LayerInfo() {
        @Override
        public String getLayerlabel() {
            return Application.get().getString(R.string.layers_speedial_bikeshare_label);
        }

        @Override
        public int getLabelBackgroundDrawableId() {
            return R.drawable.speed_dial_bikeshare_item_label;
        }

        @Override
        public int getIconDrawableId() {
            return R.drawable.ic_directions_bike_white;
        }

        @Override
        public int getLayerColor() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                return Application.get().getColor(R.color.layer_bikeshare_color);
            } else {
                //noinspection deprecation
                return Application.get().getResources().getColor(R.color.layer_bikeshare_color);
            }
        }

        @Override
        public String getSharedPreferenceKey() {
            return Application.get().getString(R.string.preference_key_layer_bikeshare_visible);
        }

        @Override
        public String getId() {
            return LAYER_ID_BIKESHARE;
        }

        @Override
        public boolean isAvailable() {
            return Application.isBikeshareEnabled();
        }

        @Override
        public boolean defaultVisible() {
            return true;
        }
    };

    /**
     * Information necessary to create the vehicles option on the Layers speed dial.
     */
    public static final LayerInfo vehicleLayerInfo = new LayerInfo() {
        @Override
        public String getLayerlabel() {
            return Application.get().getString(R.string.layers_speedial_vehicle_label);
        }

        @Override
        public int getLabelBackgroundDrawableId() {
            return R.drawable.speed_dial_vehicle_item_label;
        }

        @Override
        public int getIconDrawableId() {
            return R.drawable.ic_directions_bus_white;
        }

        @Override
        public int getLayerColor() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                return Application.get().getColor(R.color.layer_vehicle_color);
            } else {
                //noinspection deprecation
                return Application.get().getResources().getColor(R.color.layer_vehicle_color);
            }
        }

        @Override
        public String getSharedPreferenceKey() {
            return Application.get().getString(R.string.preference_key_layer_vehicles_visible);
        }

        @Override
        public String getId() {
            return LAYER_ID_VEHICLES;
        }

        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public boolean defaultVisible() {
            return true;
        }
    };

    /**
     * All known layers, in speed-dial order (index 0 is closest to the FAB).
     */
    private static final LayerInfo[] ALL_LAYERS = {bikeshareLayerInfo, vehicleLayerInfo};

    /**
     * @return the layers currently available for the active region/configuration, in speed-dial
     * order. Layers that report {@code isAvailable() == false} are omitted.
     */
    public static List<LayerInfo> getAvailableLayers() {
        List<LayerInfo> available = new ArrayList<>(ALL_LAYERS.length);
        for (LayerInfo layer : ALL_LAYERS) {
            if (layer.isAvailable()) {
                available.add(layer);
            }
        }
        return available;
    }

    /**
     * @return true if at least one layer is available to offer the user (used to decide whether the
     * layers FAB should be shown).
     */
    public static boolean hasAnyAvailableLayer() {
        return !getAvailableLayers().isEmpty();
    }

    /**
     * @return true if the given layer is available and currently toggled visible by the user (or by
     * its default when no preference has been stored).
     */
    public static boolean isLayerVisible(LayerInfo layer) {
        return layer.isAvailable() && Application.getPrefs()
                .getBoolean(layer.getSharedPreferenceKey(), layer.defaultVisible());
    }

    /**
     * Persist the visibility of the given layer to shared preferences. Used by explicit actions
     * (e.g. the "Show vehicles on map" trip menu) that need a layer shown regardless of its current
     * toggle state; the change is read back by {@link #isLayerVisible(LayerInfo)} and reflected in
     * the layers speed dial the next time it is (re)built.
     *
     * @param layer the layer whose visibility to store
     * @param visible the new visibility state to persist
     */
    public static void setLayerVisible(LayerInfo layer, boolean visible) {
        Application.getPrefs().edit().putBoolean(layer.getSharedPreferenceKey(), visible).apply();
    }

    /**
     * @return true if the bikeshare layer is active and visible
     */
    public static boolean isBikeshareLayerVisible() {
        return isLayerVisible(bikeshareLayerInfo);
    }

    /**
     * @return true if the vehicles layer is active and visible
     */
    public static boolean isVehiclesLayerVisible() {
        return isLayerVisible(vehicleLayerInfo);
    }
}
