import { computed, ref } from "vue";

/**
 * Reusable mobile bottom-sheet swipe-down-to-dismiss composable.
 * Only activates on mobile viewports (< 768px) when the inner scrollable body is already at the top
 * (`scrollTop <= 1`) and the touch did not start inside an interactive chart SVG.
 */
export function useSwipeDismiss(
  onDismiss: () => void,
  scrollSelector: string,
  maxMobileWidth = 768
) {
  const dragY = ref(0);
  const isDragging = ref(false);

  let startX = 0;
  let startY = 0;
  let startTime = 0;
  let tracking = false;
  let lockedVertical = false;

  const onTouchStart = (e: TouchEvent) => {
    if (typeof window === "undefined" || window.innerWidth >= maxMobileWidth) return;
    if (e.touches.length !== 1) return;
    const target = e.target as HTMLElement | null;
    if (target?.closest("svg, input[type='range']")) return;

    const surface = e.currentTarget as HTMLElement | null;
    const scrollEl = surface?.querySelector(scrollSelector) as HTMLElement | null;
    const inScrollable = scrollEl ? scrollEl.contains(target) : false;
    if (inScrollable && scrollEl && scrollEl.scrollTop > 1) return;

    const t = e.touches[0]!;
    startX = t.clientX;
    startY = t.clientY;
    startTime = performance.now();
    tracking = true;
    lockedVertical = false;
    dragY.value = 0;
  };

  const onTouchMove = (e: TouchEvent) => {
    if (!tracking || e.touches.length !== 1) return;
    const t = e.touches[0]!;
    const dx = t.clientX - startX;
    const dy = t.clientY - startY;

    if (!lockedVertical) {
      if (Math.abs(dx) > 10 && Math.abs(dx) > Math.abs(dy)) {
        tracking = false;
        return;
      }
      if (dy <= 6) return;
      // Re-verify scroll is still at top before grabbing the sheet
      const surface = e.currentTarget as HTMLElement | null;
      const scrollEl = surface?.querySelector(scrollSelector) as HTMLElement | null;
      if (scrollEl && scrollEl.scrollTop > 1) {
        tracking = false;
        return;
      }
      lockedVertical = true;
      isDragging.value = true;
    }

    if (dy > 0) {
      e.preventDefault();
      dragY.value = dy;
    } else {
      dragY.value = 0;
    }
  };

  const onTouchEnd = () => {
    if (!tracking) return;
    const elapsed = Math.max(1, performance.now() - startTime);
    const velocity = dragY.value / elapsed;
    const shouldDismiss = lockedVertical && (dragY.value > 88 || (dragY.value > 32 && velocity > 0.5));

    tracking = false;
    lockedVertical = false;
    isDragging.value = false;
    dragY.value = 0;

    if (shouldDismiss) {
      onDismiss();
    }
  };

  const swipeStyle = computed(() =>
    dragY.value > 0
      ? {
          transform: `translateY(${dragY.value}px)`,
          transition: "none",
        }
      : undefined
  );

  const swipeListeners = {
    touchstart: onTouchStart,
    touchmove: onTouchMove,
    touchend: onTouchEnd,
    touchcancel: onTouchEnd,
  };

  return { swipeStyle, swipeListeners, isDragging };
}
