import type React from "react";

/**
 * Shared WAI-ARIA horizontal tablist keyboard navigation helper.
 * Supports ArrowLeft, ArrowRight, Home, and End with wrap-around.
 */
export function getNextRovingTabIndex(
  key: string,
  currentIndex: number,
  totalTabs: number
): number | null {
  if (totalTabs <= 0) return null;
  switch (key) {
    case "ArrowRight":
      return (currentIndex + 1) % totalTabs;
    case "ArrowLeft":
      return (currentIndex - 1 + totalTabs) % totalTabs;
    case "Home":
      return 0;
    case "End":
      return totalTabs - 1;
    default:
      return null;
  }
}

export function focusTabById(tabId: string) {
  const el = document.getElementById(tabId);
  if (el instanceof HTMLElement) {
    el.focus();
  }
}

export function handleRovingTabKey(
  event: React.KeyboardEvent<HTMLButtonElement>,
  currentIndex: number,
  tabIds: readonly string[],
  onSelectIndex: (nextIndex: number) => void
) {
  const nextIndex = getNextRovingTabIndex(event.key, currentIndex, tabIds.length);
  if (nextIndex === null) return;
  event.preventDefault();
  onSelectIndex(nextIndex);
  const nextId = tabIds[nextIndex];
  if (nextId) {
    focusTabById(nextId);
  }
}
