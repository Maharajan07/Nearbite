import { Client, type IMessage, type StompSubscription } from '@stomp/stompjs';
import { useEffect, useRef, useState } from 'react';
import { env } from '@/config/env';
import { refreshSessionSilently } from '@/lib/api';
import { useAuthStore } from '@/stores/authStore';

export interface StompTopicBinding {
  destination: string;
  onMessage: (payload: unknown) => void;
}

function resolveBrokerUrl(): string {
  const configured = env.wsBaseUrl;
  if (configured.startsWith('ws://') || configured.startsWith('wss://')) {
    return configured;
  }
  if (typeof window !== 'undefined') {
    const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    const path = configured.startsWith('/') ? configured : `/${configured}`;
    return `${proto}//${window.location.host}${path}`;
  }
  return 'ws://localhost:8080/ws';
}

export function useStompRealtime({
  enabled,
  topics,
  onReconnect,
}: {
  enabled: boolean;
  topics: StompTopicBinding[];
  onReconnect?: () => void;
}) {
  const [connected, setConnected] = useState(false);
  const accessToken = useAuthStore((s) => s.accessToken);
  const topicsRef = useRef(topics);
  topicsRef.current = topics;
  const onReconnectRef = useRef(onReconnect);
  onReconnectRef.current = onReconnect;
  const hadConnectedBeforeRef = useRef(false);

  const topicKey = topics.map((t) => t.destination).join('|');

  useEffect(() => {
    if (!enabled || topics.length === 0 || typeof WebSocket === 'undefined') {
      setConnected(false);
      return;
    }

    let disposed = false;
    let subscriptions: StompSubscription[] = [];

    const client = new Client({
      brokerURL: resolveBrokerUrl(),
      reconnectDelay: 3000,
      heartbeatIncoming: 15000,
      heartbeatOutgoing: 15000,
      beforeConnect: async () => {
        let token = useAuthStore.getState().accessToken;
        if (!token && useAuthStore.getState().refreshToken) {
          token = await refreshSessionSilently();
        }
        if (token) {
          client.connectHeaders = { Authorization: `Bearer ${token}` };
        }
      },
      onConnect: () => {
        if (disposed) return;
        setConnected(true);
        subscriptions.forEach((s) => s.unsubscribe());
        subscriptions = topicsRef.current.map((binding) =>
          client.subscribe(binding.destination, (msg: IMessage) => {
            try {
              const parsed = JSON.parse(msg.body) as unknown;
              binding.onMessage(parsed);
            } catch {
              binding.onMessage(msg.body);
            }
          }),
        );
        if (hadConnectedBeforeRef.current) {
          onReconnectRef.current?.();
        }
        hadConnectedBeforeRef.current = true;
      },
      onStompError: (frame) => {
        setConnected(false);
        const msg = frame.headers?.message ?? '';
        if (msg.includes('JWT_EXPIRED') || msg.includes('Access') || msg.includes('Denied')) {
          void refreshSessionSilently();
        }
      },
      onWebSocketClose: () => {
        if (!disposed) {
          setConnected(false);
        }
      },
      onWebSocketError: () => {
        if (!disposed) {
          setConnected(false);
        }
      },
    });

    client.activate();

    return () => {
      disposed = true;
      subscriptions.forEach((s) => {
        try {
          s.unsubscribe();
        } catch {
          // ignore
        }
      });
      setConnected(false);
      void client.deactivate();
    };
  }, [enabled, topicKey, Boolean(accessToken)]);

  return { connected };
}
