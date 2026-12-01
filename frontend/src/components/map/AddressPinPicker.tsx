import { LocateFixed, MapPin } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Button } from '@/components/ui';
import { env } from '@/config/env';

interface AddressPinPickerProps {
  lat: number;
  lng: number;
  onChange: (coords: { lat: number; lng: number }) => void;
  hotelLat?: number | null;
  hotelLng?: number | null;
  hotelName?: string | null;
}

export function AddressPinPicker({
  lat,
  lng,
  onChange,
  hotelLat,
  hotelLng,
  hotelName,
}: AddressPinPickerProps) {
  const { t } = useTranslation();
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<import('leaflet').Map | null>(null);
  const markerRef = useRef<import('leaflet').Marker | null>(null);
  const onChangeRef = useRef(onChange);
  onChangeRef.current = onChange;

  const [locating, setLocating] = useState(false);

  useEffect(() => {
    let active = true;
    const el = containerRef.current;
    if (!el) return;

    void (async () => {
      const [L] = await Promise.all([
        import('leaflet'),
        import('leaflet/dist/leaflet.css'),
      ]);
      if (!active || !containerRef.current) return;

      const map = L.map(containerRef.current, {
        center: [lat, lng],
        zoom: 15,
        zoomControl: true,
      });

      L.tileLayer(env.mapTileUrl, {
        attribution: env.mapAttribution,
        maxZoom: 19,
      }).addTo(map);

      if (hotelLat != null && hotelLng != null) {
        const hotelIcon = L.divIcon({
          className: '',
          html: '<div style="width:16px;height:16px;border-radius:9999px;background:#1F7A4C;border:3px solid #ffffff;box-shadow:0 2px 6px rgba(0,0,0,.35)"></div>',
          iconSize: [16, 16],
          iconAnchor: [8, 8],
        });
        const hotelMarker = L.marker([hotelLat, hotelLng], { icon: hotelIcon }).addTo(map);
        if (hotelName) {
          hotelMarker.bindTooltip(hotelName, { direction: 'top', offset: [0, -8] });
        }
      }

      const pinIcon = L.divIcon({
        className: '',
        html: '<div style="width:26px;height:26px;border-radius:9999px 9999px 9999px 0;transform:rotate(-45deg);background:#E84C22;border:3px solid #ffffff;box-shadow:0 4px 10px rgba(232,76,34,.45)"></div>',
        iconSize: [26, 26],
        iconAnchor: [13, 26],
      });

      const marker = L.marker([lat, lng], {
        draggable: true,
        icon: pinIcon,
      }).addTo(map);

      marker.on('dragend', () => {
        const pos = marker.getLatLng();
        onChangeRef.current({
          lat: Number(pos.lat.toFixed(6)),
          lng: Number(pos.lng.toFixed(6)),
        });
      });

      map.on('click', (ev) => {
        marker.setLatLng(ev.latlng);
        onChangeRef.current({
          lat: Number(ev.latlng.lat.toFixed(6)),
          lng: Number(ev.latlng.lng.toFixed(6)),
        });
      });

      mapRef.current = map;
      markerRef.current = marker;
    })();

    return () => {
      active = false;
      markerRef.current = null;
      mapRef.current?.remove();
      mapRef.current = null;
    };
    // Initialize map once; updates handled in the coordinate effect below
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    const marker = markerRef.current;
    if (!map || !marker) return;
    const current = marker.getLatLng();
    if (Math.abs(current.lat - lat) > 0.00001 || Math.abs(current.lng - lng) > 0.00001) {
      marker.setLatLng([lat, lng]);
      map.panTo([lat, lng]);
    }
  }, [lat, lng]);

  const handleUseGps = () => {
    if (!navigator.geolocation) return;
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        setLocating(false);
        onChange({
          lat: Number(pos.coords.latitude.toFixed(6)),
          lng: Number(pos.coords.longitude.toFixed(6)),
        });
      },
      () => {
        setLocating(false);
      },
      { timeout: 6000 },
    );
  };

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="inline-flex items-center gap-1.5 text-xs text-text-muted">
          <MapPin className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
          <span>{t('checkout.pinHint')}</span>
        </p>
        <Button
          type="button"
          variant="secondary"
          size="sm"
          loading={locating}
          onClick={handleUseGps}
          leftIcon={<LocateFixed className="h-3.5 w-3.5" />}
        >
          {t('checkout.useGpsPin')}
        </Button>
      </div>
      <div
        ref={containerRef}
        aria-label={t('checkout.pinHint')}
        className="h-56 w-full overflow-hidden rounded-card border border-border bg-surface-muted"
      />
      <p className="text-[11px] text-text-subtle tabular-nums">
        {lat.toFixed(5)}, {lng.toFixed(5)}
      </p>
    </div>
  );
}
