import { isDynamicRecord, isString } from "@openbot/contracts/runtime-values";
import { type NativeModule, requireOptionalNativeModule } from "expo";
import { supportLog, supportLogValue } from "@/features/support/model/support-log";
import { pendingNavigation } from "@/shared/lib/pending-navigation";
import { isAndroid } from "@/shared/lib/platform";

export type AssistantLaunchAction = "ask" | "dictate" | "voice";

export type AndroidAssistantLaunch =
  | { mode: "assist"; source: string; query: string | null; action: AssistantLaunchAction | null }
  | { mode: "settings"; source: string };

export interface AndroidAssistantConfig {
  mode: string;
  agentName: string;
  glowColor: string;
  placeholder: string;
  avatarPath: string | null;
}

interface RawAndroidAssistantLaunchEvent {
  mode?: unknown;
  source?: unknown;
  query?: unknown;
  action?: unknown;
}

declare class AndroidAssistantNativeModule extends NativeModule<{
  onAssistantLaunch: (event: RawAndroidAssistantLaunchEvent) => void;
}> {
  isDefaultAssistant(): boolean;
  requestDefaultAssistant(): boolean;
  openAssistantSettings(): boolean;
  setAssistantConfig(mode: string, agentName: string, glowColor: string, placeholder: string, avatarPath: string): void;
}

const native = isAndroid ? requireOptionalNativeModule<AndroidAssistantNativeModule>("OpenBotAndroidAssistant") : null;

export const androidAssistantSupported = isAndroid && native !== null;

let listening = false;
const opener = pendingNavigation<AndroidAssistantLaunch>();

function decodeAction(value: unknown): AssistantLaunchAction | null {
  if (value === "ask" || value === "dictate" || value === "voice") return value;
  return null;
}

function decodeLaunch(event: unknown): AndroidAssistantLaunch | null {
  if (!isDynamicRecord(event)) return null;
  const source = isString(event.source) ? event.source : "assist_intent";
  if (event.mode === "settings") return { mode: "settings", source };
  if (event.mode === "assist") {
    const query = isString(event.query) && event.query.trim() ? event.query.trim() : null;
    const action = decodeAction(event.action);
    return { mode: "assist", source, query, action };
  }
  return null;
}

export function installAndroidAssistant(): void {
  if (listening || !native) return;
  listening = true;
  native.addListener("onAssistantLaunch", (event) => {
    const launch = decodeLaunch(event);
    if (!launch) return;
    supportLog.add("info", "app", `Android assistant launch: ${launch.mode} (${launch.source})`);
    opener.receive(launch);
  });
}

export function setAndroidAssistantNavigator(open: (launch: AndroidAssistantLaunch) => void): () => void {
  return opener.setNavigator(open);
}

export function resetAndroidAssistant(): void {
  opener.reset();
}

export function isDefaultAndroidAssistant(): boolean {
  if (!native) return false;
  try {
    return native.isDefaultAssistant();
  } catch (error) {
    supportLog.add("warn", "app", `Default assistant check failed: ${supportLogValue(error)}`);
    return false;
  }
}

export function requestDefaultAndroidAssistant(): boolean {
  if (!native) return false;
  try {
    return native.requestDefaultAssistant();
  } catch (error) {
    supportLog.add("warn", "app", `Default assistant request failed: ${supportLogValue(error)}`);
    return false;
  }
}

export function openAndroidAssistantSettings(): boolean {
  if (!native) return false;
  try {
    return native.openAssistantSettings();
  } catch (error) {
    supportLog.add("warn", "app", `Assistant settings open failed: ${supportLogValue(error)}`);
    return false;
  }
}

export function setAndroidAssistantConfig(config: AndroidAssistantConfig): void {
  if (!native) return;
  try {
    native.setAssistantConfig(
      config.mode,
      config.agentName,
      config.glowColor,
      config.placeholder,
      config.avatarPath ?? "",
    );
  } catch (error) {
    supportLog.add("warn", "app", `Assistant config sync failed: ${supportLogValue(error)}`);
  }
}
