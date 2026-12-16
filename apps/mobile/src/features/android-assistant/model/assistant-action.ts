import { create } from "zustand";
import * as LockedKeychain from "@/shared/lib/locked-keychain";

export const ASSISTANT_ACTIONS = ["overlay", "voice", "ask", "dictate"] as const;
export type AssistantAction = (typeof ASSISTANT_ACTIONS)[number];

export const DEFAULT_ASSISTANT_ACTION: AssistantAction = "overlay";

const KEY = "openbot.mobile.androidAssistantAction.v1";

export const useAssistantAction = create<{ action: AssistantAction; ready: boolean }>(() => ({
  action: DEFAULT_ASSISTANT_ACTION,
  ready: false,
}));

function decodeAssistantAction(stored: string | null): AssistantAction {
  if (stored === "overlay" || stored === "voice" || stored === "ask" || stored === "dictate") return stored;
  return DEFAULT_ASSISTANT_ACTION;
}

export function loadAssistantAction(): void {
  if (useAssistantAction.getState().ready) return;
  try {
    useAssistantAction.setState({ action: decodeAssistantAction(LockedKeychain.getItem(KEY)), ready: true });
  } catch {
    useAssistantAction.setState({ action: DEFAULT_ASSISTANT_ACTION, ready: true });
  }
}

export async function saveAssistantAction(action: AssistantAction): Promise<void> {
  const previous = useAssistantAction.getState().action;
  useAssistantAction.setState({ action, ready: true });
  try {
    await LockedKeychain.setItemAsync(KEY, action);
  } catch (error) {
    useAssistantAction.setState({ action: previous });
    throw error;
  }
}
