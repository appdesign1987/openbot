import type { MobileTextKey } from "@openbot/i18n/mobile";
import { router, useFocusEffect } from "expo-router";
import { Typography } from "heroui-native";
import Check from "lucide-react-native/icons/check";
import ExternalLink from "lucide-react-native/icons/external-link";
import Sparkles from "lucide-react-native/icons/sparkles";
import { useCallback, useEffect, useState } from "react";
import { AppState, View } from "react-native";
import { useCSSVariable } from "uniwind";
import { BloubAvatarThumbnail } from "@/features/agents/components/bloub-avatar";
import { showFailureAlert } from "@/features/analytics/failure-reports";
import { useMobileSession } from "@/features/auth/context/mobile-session-context";
import {
  SettingsContent,
  SettingsNote,
  SettingsRow,
  SettingsSection,
} from "@/features/settings/components/settings-content";
import { RowIcon } from "@/features/settings/components/settings-row-icon";
import { useMobileWorkspaceSelector } from "@/features/workspace/context/mobile-workspace-context";
import { haptics } from "@/shared/lib/haptics";
import { useText } from "@/shared/lib/text";
import {
  androidAssistantSupported,
  isDefaultAndroidAssistant,
  openAndroidAssistantSettings,
  requestDefaultAndroidAssistant,
} from "../android-assistant-native";
import {
  ASSISTANT_ACTIONS,
  type AssistantAction,
  loadAssistantAction,
  saveAssistantAction,
  useAssistantAction,
} from "../model/assistant-action";
import { loadAssistantAgent, useAssistantAgent } from "../model/assistant-agent";

const AGENT_AVATAR_SIZE = 32;

const ACTION_COPY: Record<AssistantAction, { title: MobileTextKey; detail: MobileTextKey }> = {
  overlay: {
    title: "mobile.settings.digitalAssistant.action.overlay.title",
    detail: "mobile.settings.digitalAssistant.action.overlay.detail",
  },
  voice: {
    title: "mobile.settings.digitalAssistant.action.voice.title",
    detail: "mobile.settings.digitalAssistant.action.voice.detail",
  },
  ask: {
    title: "mobile.settings.digitalAssistant.action.ask.title",
    detail: "mobile.settings.digitalAssistant.action.ask.detail",
  },
  dictate: {
    title: "mobile.settings.digitalAssistant.action.dictate.title",
    detail: "mobile.settings.digitalAssistant.action.dictate.detail",
  },
};

function useChosenAgent() {
  const target = useAssistantAgent((state) => state.target);
  const agent = useMobileWorkspaceSelector((current) =>
    target ? current.agents.find((item) => item.serverId === target.serverId && item.id === target.agentId) : null,
  );
  const server = useMobileWorkspaceSelector((current) =>
    agent ? current.servers.find((item) => item.id === agent.serverId) : null,
  );
  return { target, agent: agent ?? null, serverName: server?.name ?? null };
}

export function DigitalAssistantSettingsScreen() {
  const { t } = useText();
  const { session } = useMobileSession();
  const accent = String(useCSSVariable("--openbot-accent"));
  const muted = String(useCSSVariable("--openbot-text-grouped-secondary"));
  const apiUrl = session?.apiUrl;
  const userId = session?.user.id;
  const action = useAssistantAction((state) => state.action);
  const actionReady = useAssistantAction((state) => state.ready);
  const hasAgents = useMobileWorkspaceSelector((current) => current.agents.length > 0);
  const { target, agent, serverName } = useChosenAgent();
  const [isDefault, setIsDefault] = useState(() => isDefaultAndroidAssistant());
  const [openFailed, setOpenFailed] = useState(false);

  const refreshStatus = useCallback(() => {
    setIsDefault(isDefaultAndroidAssistant());
  }, []);

  useEffect(() => {
    loadAssistantAction();
    if (apiUrl && userId) void loadAssistantAgent(apiUrl, userId);
  }, [apiUrl, userId]);

  useFocusEffect(
    useCallback(() => {
      refreshStatus();
    }, [refreshStatus]),
  );

  useEffect(() => {
    const subscription = AppState.addEventListener("change", (state) => {
      if (state === "active") refreshStatus();
    });
    return () => subscription.remove();
  }, [refreshStatus]);

  if (!androidAssistantSupported) {
    return (
      <SettingsContent>
        <SettingsNote>{t("mobile.settings.digitalAssistant.unsupported")}</SettingsNote>
      </SettingsContent>
    );
  }

  const chooseAction = (next: AssistantAction) => {
    if (!actionReady || next === action) return;
    void haptics.selection();
    void saveAssistantAction(next).catch((error: unknown) => {
      showFailureAlert(error, "settings", t("mobile.settings.saveFailed"));
    });
  };

  const openSystemSetup = () => {
    const opened = isDefault ? openAndroidAssistantSettings() : requestDefaultAndroidAssistant();
    setOpenFailed(!opened);
  };

  const agentTitle = agent
    ? agent.name
    : target
      ? t("mobile.settings.shortcuts.unavailable")
      : t("mobile.settings.digitalAssistant.agent.automatic");

  const agentDetail = agent
    ? (serverName ?? undefined)
    : hasAgents
      ? t("mobile.settings.digitalAssistant.agent.automaticDetail")
      : t("mobile.settings.shortcuts.card.noAgents");

  return (
    <SettingsContent>
      <SettingsSection
        title={t("mobile.settings.digitalAssistant.agent.pickerTitle")}
        footer={t("mobile.settings.digitalAssistant.agent.footer")}
      >
        <SettingsRow
          disabled={!hasAgents}
          supportingText={agentDetail}
          leading={
            agent ? (
              <BloubAvatarThumbnail
                agentId={agent.id}
                serverId={agent.serverId}
                hue={agent.avatarHue}
                color={agent.avatarColor}
                seed={agent.avatarSeed}
                size={AGENT_AVATAR_SIZE}
              />
            ) : (
              <View
                className="items-center justify-center rounded-full bg-grouped-border"
                style={{ width: AGENT_AVATAR_SIZE, height: AGENT_AVATAR_SIZE }}
              >
                <Sparkles size={16} color={muted} />
              </View>
            )
          }
          onPress={() => router.push("/settings/digital-assistant-agent")}
        >
          <Typography.Paragraph numberOfLines={2}>{agentTitle}</Typography.Paragraph>
        </SettingsRow>
      </SettingsSection>

      <SettingsSection
        footer={
          openFailed
            ? t("mobile.settings.digitalAssistant.openSettingsFailed")
            : t("mobile.settings.digitalAssistant.footer")
        }
      >
        <SettingsRow
          value={t(
            isDefault
              ? "mobile.settings.digitalAssistant.status.default"
              : "mobile.settings.digitalAssistant.status.notSet",
          )}
        >
          <Typography.Paragraph>{t("mobile.settings.digitalAssistant.status.title")}</Typography.Paragraph>
        </SettingsRow>
        <SettingsRow
          leading={<RowIcon icon={isDefault ? ExternalLink : Sparkles} tone={isDefault ? "muted" : "accent"} />}
          disclosure={false}
          onPress={openSystemSetup}
        >
          <Typography.Paragraph className={isDefault ? undefined : "text-accent"}>
            {t(
              isDefault
                ? "mobile.settings.digitalAssistant.openSettings"
                : "mobile.settings.digitalAssistant.setDefault",
            )}
          </Typography.Paragraph>
        </SettingsRow>
      </SettingsSection>

      <SettingsSection title={t("mobile.settings.digitalAssistant.action.title")}>
        {ASSISTANT_ACTIONS.map((item) => {
          const checked = action === item;
          const copy = ACTION_COPY[item];
          return (
            <SettingsRow
              key={item}
              checked={checked}
              disclosure={false}
              disabled={!actionReady}
              supportingText={t(copy.detail)}
              trailing={checked ? <Check size={18} color={accent} /> : null}
              onPress={() => chooseAction(item)}
            >
              <Typography.Paragraph>{t(copy.title)}</Typography.Paragraph>
            </SettingsRow>
          );
        })}
      </SettingsSection>
    </SettingsContent>
  );
}
