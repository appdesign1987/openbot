import type { ShortcutTarget } from "@/features/shortcuts/model/shortcut-target";

export interface AssistantAgentRef {
  id: string;
  serverId: string;
}

export interface ResolveAssistantAgentInput {
  chosen: ShortcutTarget | null;
  agents: readonly AssistantAgentRef[];
  activeAgents: readonly AssistantAgentRef[];
  pinnedAgentIds: readonly string[];
  hiddenAgents: readonly AssistantAgentRef[];
}

export function resolveAssistantAgent({
  chosen,
  agents,
  activeAgents,
  pinnedAgentIds,
  hiddenAgents,
}: ResolveAssistantAgentInput): ShortcutTarget | null {
  if (chosen) {
    const matched = agents.find((agent) => agent.serverId === chosen.serverId && agent.id === chosen.agentId);
    if (matched) return { serverId: matched.serverId, agentId: matched.id };
  }
  for (const pinnedId of pinnedAgentIds) {
    const pinned = activeAgents.find((agent) => agent.id === pinnedId);
    if (pinned) return { serverId: pinned.serverId, agentId: pinned.id };
  }
  const firstActive = activeAgents[0];
  if (firstActive) return { serverId: firstActive.serverId, agentId: firstActive.id };

  const hiddenKeys = new Set(hiddenAgents.map((agent) => `${agent.serverId}/${agent.id}`));
  const firstVisible = agents.find((agent) => !hiddenKeys.has(`${agent.serverId}/${agent.id}`));
  if (firstVisible) return { serverId: firstVisible.serverId, agentId: firstVisible.id };

  const fallback = agents[0];
  return fallback ? { serverId: fallback.serverId, agentId: fallback.id } : null;
}
