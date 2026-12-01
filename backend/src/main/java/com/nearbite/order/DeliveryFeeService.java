package com.nearbite.order;

import com.nearbite.common.settings.AppSetting;
import com.nearbite.common.settings.AppSettingRepository;
import org.springframework.stereotype.Service;

@Service
public class DeliveryFeeService {

    public record DeliveryFeeConfig(
            double radiusKm,
            int baseFeePaise,
            double freeDistanceKm,
            int perKmFeePaise
    ) {
    }

    private final AppSettingRepository settingRepository;

    public DeliveryFeeService(AppSettingRepository settingRepository) {
        this.settingRepository = settingRepository;
    }

    public DeliveryFeeConfig loadConfig() {
        return new DeliveryFeeConfig(
                readDouble("delivery_radius_km", 7.0),
                readInt("delivery_base_fee_paise", 2000),
                readDouble("delivery_free_distance_km", 2.0),
                readInt("delivery_per_km_fee_paise", 800));
    }

    public int computeFeePaise(double distanceKm, DeliveryFeeConfig config) {
        if (distanceKm <= config.freeDistanceKm()) {
            return config.baseFeePaise();
        }
        double extraKm = distanceKm - config.freeDistanceKm();
        int extraFeePaise = (int) Math.round(extraKm * config.perKmFeePaise());
        return config.baseFeePaise() + Math.max(0, extraFeePaise);
    }

    private double readDouble(String key, double fallback) {
        return settingRepository.findById(key)
                .map(AppSetting::getValue)
                .map(v -> {
                    try {
                        return Double.parseDouble(v);
                    } catch (NumberFormatException ex) {
                        return fallback;
                    }
                })
                .orElse(fallback);
    }

    private int readInt(String key, int fallback) {
        return settingRepository.findById(key)
                .map(AppSetting::getValue)
                .map(v -> {
                    try {
                        return Integer.parseInt(v);
                    } catch (NumberFormatException ex) {
                        return fallback;
                    }
                })
                .orElse(fallback);
    }
}
