import catalogJson from "../data/portal-catalog.json" with { type: "json" };

export interface PortalCommandItem {
  prompt: string;
  requiresAccessibility: boolean;
  requiresNotificationAccess?: boolean;
  worksWithoutAccessibility: boolean;
  note: string;
}

export interface PortalCommandCategory {
  category: string;
  chipLabel: string;
  summary: string;
  commands: PortalCommandItem[];
}

export interface RestrictedSettingsGuide {
  title: string;
  appliesTo: string;
  whyItHappens: string;
  steps: string[];
}

export interface OemGuide {
  id: string;
  brand: string;
  marketNote: string;
  steps: string[];
}

export interface PortalCatalog {
  version: string;
  portalBaseUrl: string;
  commandCategories: PortalCommandCategory[];
  restrictedSettingsGuide: RestrictedSettingsGuide;
  oemGuides: OemGuide[];
}

export const PORTAL_CATALOG: PortalCatalog = catalogJson as PortalCatalog;
export const COMMAND_CATEGORIES = PORTAL_CATALOG.commandCategories;
export const RESTRICTED_SETTINGS_GUIDE = PORTAL_CATALOG.restrictedSettingsGuide;
export const OEM_GUIDES = PORTAL_CATALOG.oemGuides;

export const COMMAND_FILTER_CHIPS: readonly string[] = [
  "All",
  ...COMMAND_CATEGORIES.map((cat) => cat.chipLabel),
];

export function filterPortalCommands(
  query: string,
  selectedChip: string
): PortalCommandCategory[] {
  const normalizedQuery = query.trim().toLowerCase();

  return COMMAND_CATEGORIES.filter(
    (category) => selectedChip === "All" || category.chipLabel === selectedChip
  )
    .map((category) => {
      if (!normalizedQuery) return category;
      const matchesCategory =
        category.category.toLowerCase().includes(normalizedQuery) ||
        category.chipLabel.toLowerCase().includes(normalizedQuery);
      const filteredCommands = category.commands.filter(
        (item) =>
          matchesCategory ||
          item.prompt.toLowerCase().includes(normalizedQuery) ||
          item.note.toLowerCase().includes(normalizedQuery)
      );
      return {
        ...category,
        commands: filteredCommands,
      };
    })
    .filter((category) => category.commands.length > 0);
}
