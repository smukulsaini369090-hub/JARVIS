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

function normalizeSearchText(value: string): string {
  return value.toLowerCase().replace(/[-_\u2010-\u2015]+/g, "");
}

function matchesSearchText(haystack: string, rawQuery: string, compactQuery: string): boolean {
  const lower = haystack.toLowerCase();
  if (lower.includes(rawQuery)) return true;
  if (!compactQuery) return false;
  return normalizeSearchText(lower).includes(compactQuery);
}

export function filterPortalCommands(
  query: string,
  selectedChip: string
): PortalCommandCategory[] {
  const normalizedQuery = query.trim().toLowerCase();
  const compactQuery = normalizeSearchText(normalizedQuery);

  return COMMAND_CATEGORIES.filter(
    (category) => selectedChip === "All" || category.chipLabel === selectedChip
  )
    .map((category) => {
      if (!normalizedQuery) return category;
      const matchesCategory =
        matchesSearchText(category.category, normalizedQuery, compactQuery) ||
        matchesSearchText(category.chipLabel, normalizedQuery, compactQuery);
      const filteredCommands = category.commands.filter(
        (item) =>
          matchesCategory ||
          matchesSearchText(item.prompt, normalizedQuery, compactQuery) ||
          matchesSearchText(item.note, normalizedQuery, compactQuery)
      );
      return {
        ...category,
        commands: filteredCommands,
      };
    })
    .filter((category) => category.commands.length > 0);
}
