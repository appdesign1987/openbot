import { avatarHeadColor } from "@openbot/brand/bloub-avatar";
import { useEffect, useRef, useState } from "react";
import { loadPlushPicture } from "@/features/agents/model/plush/plush-picture";
import { whenUnlocked } from "@/features/app-lock/model/app-lock";
import { useMobileSession } from "@/features/auth/context/mobile-session-context";
import { useVoiceDictationAvailable } from "@/features/chat/components/use-voice-dictation";
import {
  requestComposerAction,
  requestComposerFocus,
  requestComposerText,
} from "@/features/chat/model/composer-requests";
import { outboxChatKey } from "@/features/chat/model/outbox";
import { useAgentAccessLevels } from "@/features/servers/model/use-server-roles";
import { liveVoiceWebRtc } from "@/features/voice/model/live-voice-webrtc";
import { replyVoiceReady } from "@/features/voice/model/reply-voice";
import { speechNative } from "@/features/voice/model/speech-native";
import { useSupertonicModel } from "@/features/voice/model/supertonic-model";
import {
  beginVoiceCall,
  useGptLiveMissing,
  useVoiceCall,
  type VoiceCallMode,
  type VoiceCallTarget,
} from "@/features/voice/model/voice-call";
import { useVoiceSettings } from "@/features/voice/model/voice-settings";
import { useMobileWorkspaceSelector } from "@/features/workspace/context/mobile-workspace-context";
import { savedAgentAvatar, subscribeSavedAgentAvatars } from "@/features/workspace/model/agent-avatar-cache";
import { showsOnline } from "@/features/workspace/model/server-status";
import { useText } from "@/shared/lib/text";
import {
  type AssistantLaunchAction,
  androidAssistantSupported,
  setAndroidAssistantConfig,
  setAndroidAssistantNavigator,
} from "./android-assistant-native";
import { loadAssistantAction, useAssistantAction } from "./model/assistant-action";
import { loadAssistantAgent, useAssistantAgent } from "./model/assistant-agent";
import { resolveAssistantAgent } from "./model/resolve-assistant-agent";

const LAUNCH_READY_TIMEOUT_MS = 10_000;
const VOICE_START_TIMEOUT_MS = 12_000;
const OVERLAY_AVATAR_PIXELS = 192;
const DEFAULT_GLOW_COLOR = "#6C63FF";

interface PendingLaunch {
  id: number;
  source: string;
  query: string | null;
  action: AssistantLaunchAction | null;
}

interface PendingVoice {
  id: number;
  serverId: string;
  agentId: string;
}

function callRunsWith(target: VoiceCallTarget): boolean {
  const { request, live } = useVoiceCall.getState();
  return request?.key === outboxChatKey(target) && live?.open === true && !live.exit;
}

export function AndroidAssistantHandler({
  openChat,
  openSettings,
}: {
  openChat: (agentId: string | null, serverId?: string | null) => void;
  openSettings: () => void;
}) {
  const sequence = useRef(0);
  const openSettingsRef = useRef(openSettings);
  openSettingsRef.current = openSettings;
  const [pendingLaunch, setPendingLaunch] = useState<PendingLaunch | null>(null);
  const [pendingVoice, setPendingVoice] = useState<PendingVoice | null>(null);

  useEffect(() => {
    if (!androidAssistantSupported) return;
    return setAndroidAssistantNavigator((launch) => {
      whenUnlocked(() => {
        if (launch.mode === "settings") {
          setPendingLaunch(null);
          setPendingVoice(null);
          openSettingsRef.current();
          return;
        }
        sequence.current += 1;
        setPendingVoice(null);
        setPendingLaunch({ id: sequence.current, source: launch.source, query: launch.query, action: launch.action });
      });
    });
  }, []);

  if (!androidAssistantSupported) return null;

  return (
    <>
      <AssistantConfigSync />
      {pendingLaunch ? (
        <PendingAssistantLaunch
          key={pendingLaunch.id}
          launch={pendingLaunch}
          openChat={openChat}
          onStartVoice={(serverId, agentId) => setPendingVoice({ id: pendingLaunch.id, serverId, agentId })}
          onDone={(id) => setPendingLaunch((current) => (current?.id === id ? null : current))}
        />
      ) : null}
      {pendingVoice ? (
        <PendingAssistantVoice
          key={pendingVoice.id}
          request={pendingVoice}
          onDone={(id) => setPendingVoice((current) => (current?.id === id ? null : current))}
        />
      ) : null}
    </>
  );
}

function AssistantConfigSync() {
  const { t } = useText();
  const { session } = useMobileSession();
  const apiUrl = session?.apiUrl;
  const userId = session?.user.id;
  const agents = useMobileWorkspaceSelector((current) => current.agents);
  const activeAgents = useMobileWorkspaceSelector((current) => current.activeAgents);
  const pinnedAgentIds = useMobileWorkspaceSelector((current) => current.pinnedAgentIds);
  const hiddenAgents = useMobileWorkspaceSelector((current) => current.hiddenAgents);
  const chosen = useAssistantAgent((state) => state.target);
  const action = useAssistantAction((state) => state.action);
  const actionReady = useAssistantAction((state) => state.ready);
  const [avatarTick, setAvatarTick] = useState(0);

  useEffect(() => {
    loadAssistantAction();
    if (apiUrl && userId) void loadAssistantAgent(apiUrl, userId);
  }, [apiUrl, userId]);

  useEffect(() => subscribeSavedAgentAvatars(() => setAvatarTick((tick) => tick + 1)), []);

  const target = resolveAssistantAgent({ chosen, agents, activeAgents, pinnedAgentIds, hiddenAgents });
  const agent = target
    ? (agents.find((item) => item.serverId === target.serverId && item.id === target.agentId) ?? null)
    : null;

  const agentId = agent?.id ?? null;
  const serverId = agent?.serverId ?? null;
  const agentName = agent?.name ?? "OpenBot";
  const avatarUrl = agent?.avatarUrl ?? null;
  const avatarSeed = agent?.avatarSeed ?? null;
  const avatarHue = agent?.avatarHue ?? null;
  const avatarColor = agent?.avatarColor ?? null;
  const glowColor = avatarSeed ? avatarHeadColor(avatarSeed, avatarHue, avatarColor) : DEFAULT_GLOW_COLOR;
  const placeholder = agent
    ? t("mobile.settings.digitalAssistant.overlay.askAgent", { name: agent.name })
    : t("mobile.settings.digitalAssistant.overlay.askDefault");

  useEffect(() => {
    if (!actionReady) return;
    let cancelled = false;
    const cachedPhoto = serverId && agentId && avatarUrl ? savedAgentAvatar(serverId, agentId, avatarUrl) : null;
    if (cachedPhoto) {
      setAndroidAssistantConfig({ mode: action, agentName, glowColor, placeholder, avatarPath: cachedPhoto });
      return;
    }
    setAndroidAssistantConfig({ mode: action, agentName, glowColor, placeholder, avatarPath: null });
    if (!avatarSeed) return;
    void loadPlushPicture({
      seed: avatarSeed,
      hue: avatarHue,
      color: avatarColor,
      mood: "idle",
      pixels: OVERLAY_AVATAR_PIXELS,
      saturation: 1,
    }).then((uri) => {
      if (cancelled || !uri) return;
      setAndroidAssistantConfig({ mode: action, agentName, glowColor, placeholder, avatarPath: uri });
    });
    return () => {
      cancelled = true;
    };
  }, [action, actionReady, agentId, serverId, agentName, avatarUrl, avatarSeed, avatarHue, avatarColor, glowColor, placeholder, avatarTick]);

  return null;
}

function PendingAssistantLaunch({
  launch,
  openChat,
  onStartVoice,
  onDone,
}: {
  launch: PendingLaunch;
  openChat: (agentId: string | null, serverId?: string | null) => void;
  onStartVoice: (serverId: string, agentId: string) => void;
  onDone: (id: number) => void;
}) {
  const { session } = useMobileSession();
  const apiUrl = session?.apiUrl;
  const userId = session?.user.id;
  const serversReady = useMobileWorkspaceSelector((current) => current.serverDirectoryState === "ready");
  const agents = useMobileWorkspaceSelector((current) => current.agents);
  const activeAgents = useMobileWorkspaceSelector((current) => current.activeAgents);
  const pinnedAgentIds = useMobileWorkspaceSelector((current) => current.pinnedAgentIds);
  const hiddenAgents = useMobileWorkspaceSelector((current) => current.hiddenAgents);
  const chosen = useAssistantAgent((state) => state.target);
  const action = useAssistantAction((state) => state.action);
  const actionReady = useAssistantAction((state) => state.ready);
  const [agentLoaded, setAgentLoaded] = useState(!apiUrl || !userId);
  const handled = useRef(false);

  const openChatRef = useRef(openChat);
  openChatRef.current = openChat;
  const onStartVoiceRef = useRef(onStartVoice);
  onStartVoiceRef.current = onStartVoice;
  const onDoneRef = useRef(onDone);
  onDoneRef.current = onDone;

  useEffect(() => {
    loadAssistantAction();
    if (!apiUrl || !userId) {
      setAgentLoaded(true);
      return;
    }
    let cancelled = false;
    setAgentLoaded(false);
    void loadAssistantAgent(apiUrl, userId).finally(() => {
      if (!cancelled) setAgentLoaded(true);
    });
    return () => {
      cancelled = true;
    };
  }, [apiUrl, userId]);

  useEffect(() => {
    const timer = setTimeout(() => {
      if (handled.current) return;
      handled.current = true;
      openChatRef.current(null);
      onDoneRef.current(launch.id);
    }, LAUNCH_READY_TIMEOUT_MS);
    return () => clearTimeout(timer);
  }, [launch.id]);

  const ready = serversReady && actionReady && agentLoaded;

  useEffect(() => {
    if (!ready || handled.current) return;
    handled.current = true;
    const target = resolveAssistantAgent({ chosen, agents, activeAgents, pinnedAgentIds, hiddenAgents });
    if (!target) {
      openChatRef.current(null);
      onDoneRef.current(launch.id);
      return;
    }
    const { serverId, agentId } = target;
    const effectiveAction: AssistantLaunchAction =
      launch.action ??
      (action === "overlay" ? (launch.source === "voice_assist_intent" ? "voice" : "ask") : action);
    if (launch.query) {
      requestComposerText({ serverId, agentId, text: launch.query });
      requestComposerFocus({ serverId, agentId });
      openChatRef.current(agentId, serverId);
    } else if (effectiveAction === "dictate") {
      requestComposerAction({ serverId, agentId }, "dictate");
      openChatRef.current(agentId, serverId);
    } else if (effectiveAction === "ask") {
      requestComposerFocus({ serverId, agentId });
      openChatRef.current(agentId, serverId);
    } else {
      openChatRef.current(agentId, serverId);
      onStartVoiceRef.current(serverId, agentId);
    }
    onDoneRef.current(launch.id);
  }, [ready, launch.id, launch.source, launch.query, launch.action, action, chosen, agents, activeAgents, pinnedAgentIds, hiddenAgents]);

  return null;
}

function PendingAssistantVoice({ request, onDone }: { request: PendingVoice; onDone: (id: number) => void }) {
  const { serverId, agentId } = request;
  const onDoneRef = useRef(onDone);
  onDoneRef.current = onDone;
  const handled = useRef(false);

  const agentLoaded = useMobileWorkspaceSelector((current) =>
    current.agents.some((agent) => agent.id === agentId && agent.serverId === serverId),
  );
  const online = useMobileWorkspaceSelector((current) =>
    showsOnline(current.servers.find((server) => server.id === serverId)),
  );
  const serverLiveVoice = useMobileWorkspaceSelector((current) => current.canUseLiveVoice(serverId));
  const access = useAgentAccessLevels(serverId);
  const level = access.level(agentId);
  const accessKnown = !access.limited || level !== null;
  const viewOnly = level === "view";

  const gptLiveChosen = useVoiceSettings((state) => state.gptLive);
  const gptLiveMissing = useGptLiveMissing(serverId);
  const dictationAvailable = useVoiceDictationAvailable();
  const settingsReady = useVoiceSettings((state) => state.ready);
  const replyModelKnown = useSupertonicModel((state) => state.phase !== "unknown");
  const voiceReady = settingsReady && replyModelKnown;
  const gptLive = gptLiveChosen && serverLiveVoice && liveVoiceWebRtc !== null && !gptLiveMissing;
  const phoneVoice = Boolean(speechNative) && dictationAvailable;

  useEffect(() => {
    const timer = setTimeout(() => {
      if (handled.current) return;
      handled.current = true;
      requestComposerFocus({ serverId, agentId });
      onDoneRef.current(request.id);
    }, VOICE_START_TIMEOUT_MS);
    return () => clearTimeout(timer);
  }, [request.id, serverId, agentId]);

  const ready = agentLoaded && online && accessKnown && voiceReady;

  useEffect(() => {
    if (!ready || handled.current) return;
    handled.current = true;
    const target: VoiceCallTarget = { kind: "agent", serverId, id: agentId };
    if (!viewOnly && !callRunsWith(target)) {
      const mode: VoiceCallMode | null = gptLive ? "gpt" : phoneVoice && replyVoiceReady() ? "phone" : null;
      if (mode) beginVoiceCall(target, mode);
      else requestComposerFocus({ serverId, agentId });
    }
    onDoneRef.current(request.id);
  }, [ready, request.id, serverId, agentId, viewOnly, gptLive, phoneVoice]);

  return null;
}
