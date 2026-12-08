import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";
import {
  COMMAND_CATEGORIES,
  COMMAND_FILTER_CHIPS,
  OEM_GUIDES,
  PORTAL_CATALOG,
  RESTRICTED_SETTINGS_GUIDE,
  filterPortalCommands,
} from "../catalog.ts";

test("catalog exposes expected categories, chips, and top OEM setup guides", () => {
  assert.deepEqual(COMMAND_FILTER_CHIPS, [
    "All",
    "Chats",
    "Audio & Video",
    "Device Controls",
    "Screen Actions",
  ]);
  assert.equal(COMMAND_CATEGORIES.length, 4);
  assert.ok(RESTRICTED_SETTINGS_GUIDE.steps.length >= 4);

  const brands = OEM_GUIDES.map((g) => g.id);
  assert.deepEqual(brands, [
    "samsung",
    "xiaomi",
    "oppo-realme",
    "oneplus",
    "vivo-iqoo",
    "pixel",
  ]);
});

test("filterPortalCommands filters by chip label and search query cleanly", () => {
  const all = filterPortalCommands("", "All");
  assert.equal(all.length, 4);

  const spotifyMatches = filterPortalCommands("Spotify", "All");
  assert.equal(spotifyMatches.length, 1);
  assert.equal(spotifyMatches[0]?.category, "Media");
  assert.equal(spotifyMatches[0]?.commands.length, 1);
  assert.equal(spotifyMatches[0]?.commands[0]?.requiresAccessibility, false);

  const screenOnly = filterPortalCommands("", "Screen Actions");
  assert.equal(screenOnly.length, 1);
  assert.equal(screenOnly[0]?.category, "Navigation & Screen");
  assert.ok(screenOnly[0]?.commands.every((cmd) => cmd.requiresAccessibility));
});

test("web portal-catalog.json stays in exact 1:1 parity with Android command_catalog.json", () => {
  const androidCatalogPath = path.resolve(
    import.meta.dirname,
    "../../../../app/src/main/assets/command_catalog.json"
  );
  if (!fs.existsSync(androidCatalogPath)) {
    return;
  }

  const androidCatalog = JSON.parse(fs.readFileSync(androidCatalogPath, "utf8"));
  assert.deepEqual(PORTAL_CATALOG.commandCategories, androidCatalog.commandCategories);
  assert.deepEqual(PORTAL_CATALOG.oemGuides, androidCatalog.oemGuides);
  assert.deepEqual(PORTAL_CATALOG.restrictedSettingsGuide, androidCatalog.restrictedSettingsGuide);
});
