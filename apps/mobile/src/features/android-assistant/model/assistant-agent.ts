import { isDynamicRecord, isString } from "@openbot/contracts/runtime-values";
import * as SecureStore from "expo-secure-store";
import { create } from "zustand";
import type { ShortcutTarget } from "@/features/shortcuts/model/shortcut-target";
import { accountScope } from "@/shared/lib/account-scope";

export const useAssistantAgent = create<{
  account: string | null;
  target: ShortcutTarget | null;
  saving: boolean;
  failed: boolean;
}>(() => ({ account: null, target: null, saving: false, failed: false }));

function accountKey(apiUrl: string, userId: string): string {
  return `openbot.digital-assistant-agent.v1.${accountScope(apiUrl, userId)}`;
}

export async function loadAssistantAgent(apiUrl: string, userId: string): Promise<void> {
  const account = accountKey(apiUrl, userId);
  if (useAssistantAgent.getState().account === account) return;
  let target: ShortcutTarget | null = null;
  try {
    const value = JSON.parse((await SecureStore.getItemAsync(account)) ?? "null");
    if (isDynamicRecord(value) && isString(value.serverId) && isString(value.agentId)) {
      target = { serverId: value.serverId, agentId: value.agentId };
    }
  } catch {}
  if (useAssistantAgent.getState().account !== account) {
    useAssistantAgent.setState({ account, target, failed: false });
  }
}

export async function saveAssistantAgent(
  apiUrl: string,
  userId: string,
  target: ShortcutTarget | null,
): Promise<void> {
  const account = accountKey(apiUrl, userId);
  const previous = useAssistantAgent.getState();
  const before = previous.account === account ? previous.target : null;
  useAssistantAgent.setState({ account, target, saving: true, failed: false });
  try {
    if (target) await SecureStore.setItemAsync(account, JSON.stringify(target));
    else await SecureStore.deleteItemAsync(account);
    useAssistantAgent.setState({ saving: false });
  } catch (error) {
    if (useAssistantAgent.getState().account === account) {
      useAssistantAgent.setState({ target: before, saving: false, failed: true });
    } else {
      useAssistantAgent.setState({ saving: false });
    }
    throw error;
  }
}
