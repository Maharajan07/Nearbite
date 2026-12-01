import { useEffect, useRef } from 'react';
import { env } from '@/config/env';
import { useMotionPreference } from '@/hooks/useMotionPreference';

interface LiveTrackingMapProps {
  dropLat: number;
  dropLng: number;
  dropLabel: string;
  riderLocation: { lat: number; lng: number } | null;
}

export function LiveTrackingMap({
  dropLat,
  dropLng,
  dropLabel,
  riderLocation,
}: LiveTrackingMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<import('leaflet').Map | null>(null);
  const riderMarkerRef = useRef<import('leaflet').Marker | null>(null);
  const leafletRef = useRef<typeof import('leaflet') | null>(null);
  const animFrameRef = useRef<number | null>(null);
  const { shouldAnimate } = useMotionPreference();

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
      leafletRef.current = L;

      const centerLat = riderLocation ? (dropLat + riderLocation.lat) / 2 : dropLat;
      const centerLng = riderLocation ? (dropLng + riderLocation.lng) / 2 : dropLng;

      const map = L.map(containerRef.current, {
        center: [centerLat, centerLng],
        zoom: 14,
        zoomControl: true,
      });

      L.tileLayer(env.mapTileUrl, {
        attribution: env.mapAttribution,
        maxZoom: 19,
      }).addTo(map);

      const dropIcon = L.divIcon({
        className: '',
        html: '<div style="width:18px;height:18px;border-radius:9999px;background:#1F7A4C;border:3px solid #ffffff;box-shadow:0 2px 6px rgba(0,0,0,.35)"></div>',
        iconSize: [18, 18],
        iconAnchor: [9, 9],
      });
      L.marker([dropLat, dropLng], { icon: dropIcon }).addTo(map).bindTooltip(dropLabel);

      if (riderLocation) {
        const bikeIcon = L.divIcon({
          className: '',
          html: '<div style="width:22px;height:22px;border-radius:9999px;background:#E84C22;border:3px solid #ffffff;box-shadow:0 3px 8px rgba(232,76,34,.5)"></div>',
          iconSize: [22, 22],
          iconAnchor: [11, 11],
        });
        riderMarkerRef.current = L.marker([riderLocation.lat, riderLocation.lng], {
          icon: bikeIcon,
        }).addTo(map);
      }

      mapRef.current = map;
    })();

    return () => {
      active = false;
      if (animFrameRef.current != null) {
        cancelAnimationFrame(animFrameRef.current);
      }
      riderMarkerRef.current = null;
      mapRef.current?.remove();
      mapRef.current = null;
    };
    // Initialize map once; marker transitions smoothly in effect below
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    const L = leafletRef.current;
    if (!map || !L || !riderLocation) return;

    if (!riderMarkerRef.current) {
      const bikeIcon = L.divIcon({
        className: '',
        html: '<div style="width:22px;height:22px;border-radius:9999px;background:#E84C22;border:3px solid #ffffff;box-shadow:0 3px 8px rgba(232,76,34,.5)"></div>',
        iconSize: [22, 22],
        iconAnchor: [11, 11],
      });
      riderMarkerRef.current = L.marker([riderLocation.lat, riderLocation.lng], {
        icon: bikeIcon,
      }).addTo(map);
      return;
    }

    const marker = riderMarkerRef.current;
    const start = marker.getLatLng();
    const targetLat = riderLocation.lat;
    const targetLng = riderLocation.lng;

    if (!shouldAnimate) {
      marker.setLatLng([targetLat, targetLng]);
      return;
    }

    if (animFrameRef.current != null) {
      cancelAnimationFrame(animFrameRef.current);
    }
    const startTime = performance.now();
    const duration = 900;

    const step = (now: number) => {
      const progress = Math.min(1, (now - startTime) / duration);
      const eased = 1 - Math.pow(1 - progress, 3);
      marker.setLatLng([
        start.lat + (targetLat - start.lat) * eased,
        start.lng + (targetLng - start.lng) * eased,
      ]);
      if (progress < 1) {
        animFrameRef.current = requestAnimationFrame(step);
      }
    };
    animFrameRef.current = requestAnimationFrame(step);
  }, [riderLocation, shouldAnimate]);

  return (
    <div
      ref={containerRef}
      aria-label="Live rider map"
      className="h-52 w-full overflow-hidden rounded-card border border-border bg-surface-muted"
    />
  );
}
