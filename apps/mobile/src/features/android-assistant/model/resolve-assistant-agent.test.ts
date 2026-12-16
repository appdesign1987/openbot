import { describe, expect, it } from "vitest";
import { resolveAssistantAgent } from "./resolve-assistant-agent";

describe("resolveAssistantAgent", () => {
  const first = { serverId: "s1", id: "a1" };
  const second = { serverId: "s1", id: "a2" };
  const third = { serverId: "s2", id: "b1" };
  const agents = [first, second, third];

  it("prefers the explicitly chosen agent when present", () => {
    expect(
      resolveAssistantAgent({
        chosen: { serverId: "s2", agentId: "b1" },
        agents,
        activeAgents: [first, second],
        pinnedAgentIds: ["a2"],
        hiddenAgents: [],
      }),
    ).toEqual({ serverId: "s2", agentId: "b1" });
  });

  it("falls back to the first pinned active agent when chosen is unset or missing", () => {
    expect(
      resolveAssistantAgent({
        chosen: { serverId: "s9", agentId: "gone" },
        agents,
        activeAgents: [first, second],
        pinnedAgentIds: ["missing", "a2"],
        hiddenAgents: [],
      }),
    ).toEqual({ serverId: "s1", agentId: "a2" });
  });

  it("falls back to the first active agent when no pinned agent exists", () => {
    expect(
      resolveAssistantAgent({
        chosen: null,
        agents,
        activeAgents: [second],
        pinnedAgentIds: [],
        hiddenAgents: [],
      }),
    ).toEqual({ serverId: "s1", agentId: "a2" });
  });

  it("skips hidden agents before falling back to any remaining agent", () => {
    expect(
      resolveAssistantAgent({
        chosen: null,
        agents,
        activeAgents: [],
        pinnedAgentIds: [],
        hiddenAgents: [first, second],
      }),
    ).toEqual({ serverId: "s2", agentId: "b1" });
  });

  it("returns null when no agents exist", () => {
    expect(
      resolveAssistantAgent({
        chosen: null,
        agents: [],
        activeAgents: [],
        pinnedAgentIds: [],
        hiddenAgents: [],
      }),
    ).toBeNull();
  });
});
