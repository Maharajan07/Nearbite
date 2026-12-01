package com.nearbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.nearbite.common.settings.AppSetting;
import com.nearbite.common.settings.AppSettingRepository;
import com.nearbite.order.DeliveryFeeService.DeliveryFeeConfig;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DeliveryFeeServiceTest {

    @Test
    void computesBaseFeeWithinFreeDistanceAndPerKmAboveFreeDistance() {
        AppSettingRepository repo = mock(AppSettingRepository.class);
        when(repo.findById("delivery_radius_km")).thenReturn(Optional.of(setting("delivery_radius_km", "7")));
        when(repo.findById("delivery_base_fee_paise")).thenReturn(Optional.of(setting("delivery_base_fee_paise", "2000")));
        when(repo.findById("delivery_free_distance_km")).thenReturn(Optional.of(setting("delivery_free_distance_km", "2")));
        when(repo.findById("delivery_per_km_fee_paise")).thenReturn(Optional.of(setting("delivery_per_km_fee_paise", "800")));

        DeliveryFeeService service = new DeliveryFeeService(repo);
        DeliveryFeeConfig config = service.loadConfig();

        assertThat(service.computeFeePaise(0.4, config)).isEqualTo(2000);
        assertThat(service.computeFeePaise(2.0, config)).isEqualTo(2000);
        assertThat(service.computeFeePaise(3.5, config)).isEqualTo(3200);
        assertThat(service.computeFeePaise(5.0, config)).isEqualTo(4400);
    }

    private AppSetting setting(String key, String value) {
        AppSetting s = new AppSetting();
        s.setKey(key);
        s.setValue(value);
        return s;
    }
}
