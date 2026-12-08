import assert from "node:assert/strict";
import test from "node:test";
import { getNextRovingTabIndex } from "../tabs.ts";

test("getNextRovingTabIndex navigates horizontally with wrap-around, Home, and End", () => {
  assert.equal(getNextRovingTabIndex("ArrowRight", 0, 3), 1);
  assert.equal(getNextRovingTabIndex("ArrowRight", 2, 3), 0);
  assert.equal(getNextRovingTabIndex("ArrowLeft", 0, 3), 2);
  assert.equal(getNextRovingTabIndex("ArrowLeft", 2, 3), 1);
  assert.equal(getNextRovingTabIndex("Home", 2, 3), 0);
  assert.equal(getNextRovingTabIndex("End", 0, 3), 2);
  assert.equal(getNextRovingTabIndex("Enter", 1, 3), null);
  assert.equal(getNextRovingTabIndex("ArrowRight", 0, 0), null);
});
