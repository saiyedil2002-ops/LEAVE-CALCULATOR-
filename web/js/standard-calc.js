/**
 * Precision-safe Standard Calculator engine matching StandardCalculatorEngine.kt.
 */

export function createInitialCalcState() {
  return {
    display: "0",
    expression: "",
    accumulator: null,
    pendingOperator: null,
    resetDisplayOnNextDigit: false,
    isError: false
  };
}

const OP_SYMBOL = {
  ADD: "+",
  SUBTRACT: "−",
  MULTIPLY: "×",
  DIVIDE: "÷"
};

function formatNumber(num) {
  if (!Number.isFinite(num)) return null;
  if (Object.is(num, -0) || num === 0) return "0";
  const rounded = Number(num.toPrecision(12));
  const plain = rounded.toString();
  if (Math.abs(rounded) >= 1e15 || (Math.abs(rounded) > 0 && Math.abs(rounded) < 1e-9)) {
    return rounded.toExponential(6).replace(/\.?0+e/, "e");
  }
  return plain.length <= 16 ? plain : rounded.toPrecision(10);
}

function compute(a, b, op) {
  switch (op) {
    case "ADD": return a + b;
    case "SUBTRACT": return a - b;
    case "MULTIPLY": return a * b;
    case "DIVIDE": return b === 0 ? null : a / b;
    default: return b;
  }
}

export function inputDigit(state, digit) {
  if (state.isError) return { ...createInitialCalcState(), display: digit };
  const current = state.resetDisplayOnNextDigit || state.display === "0" ? digit : state.display + digit;
  return { ...state, display: current.slice(0, 15), resetDisplayOnNextDigit: false };
}

export function inputDecimal(state) {
  if (state.isError) return { ...createInitialCalcState(), display: "0." };
  if (state.resetDisplayOnNextDigit) return { ...state, display: "0.", resetDisplayOnNextDigit: false };
  if (state.display.includes(".")) return state;
  return { ...state, display: state.display + "." };
}

export function clearCalc() {
  return createInitialCalcState();
}

export function deleteLast(state) {
  if (state.isError) return createInitialCalcState();
  if (state.resetDisplayOnNextDigit) return state;
  const trimmed = state.display.slice(0, -1);
  return { ...state, display: trimmed === "" || trimmed === "-" ? "0" : trimmed };
}

export function toggleSign(state) {
  if (state.isError || state.display === "0") return state;
  const next = state.display.startsWith("-") ? state.display.slice(1) : `-${state.display}`;
  return { ...state, display: next };
}

export function applyPercent(state) {
  if (state.isError) return state;
  const value = Number(state.display);
  if (Number.isNaN(value)) return state;
  const percent =
    state.accumulator !== null && (state.pendingOperator === "ADD" || state.pendingOperator === "SUBTRACT")
      ? (state.accumulator * value) / 100
      : value / 100;
  const formatted = formatNumber(percent);
  if (formatted === null) return { ...createInitialCalcState(), display: "Error", isError: true };
  return { ...state, display: formatted, resetDisplayOnNextDigit: true };
}

export function inputOperator(state, op) {
  if (state.isError) return state;
  const currentValue = Number(state.display);
  if (Number.isNaN(currentValue)) return state;

  if (state.accumulator !== null && state.pendingOperator !== null && !state.resetDisplayOnNextDigit) {
    const result = compute(state.accumulator, currentValue, state.pendingOperator);
    const formatted = result === null ? null : formatNumber(result);
    if (formatted === null) return { ...createInitialCalcState(), display: "Cannot ÷ 0", isError: true };
    return {
      display: formatted,
      expression: `${formatted} ${OP_SYMBOL[op]}`,
      accumulator: result,
      pendingOperator: op,
      resetDisplayOnNextDigit: true,
      isError: false
    };
  }

  const formattedAcc = formatNumber(currentValue) || "0";
  return {
    ...state,
    expression: `${formattedAcc} ${OP_SYMBOL[op]}`,
    accumulator: currentValue,
    pendingOperator: op,
    resetDisplayOnNextDigit: true
  };
}

export function evaluateCalc(state) {
  if (state.isError) return createInitialCalcState();
  if (state.accumulator === null || state.pendingOperator === null) return state;
  const right = Number(state.display);
  if (Number.isNaN(right)) return state;
  const result = compute(state.accumulator, right, state.pendingOperator);
  const formatted = result === null ? null : formatNumber(result);
  if (formatted === null) return { ...createInitialCalcState(), display: "Cannot ÷ 0", isError: true };
  return {
    display: formatted,
    expression: `${formatNumber(state.accumulator)} ${OP_SYMBOL[state.pendingOperator]} ${formatNumber(right)} =`,
    accumulator: null,
    pendingOperator: null,
    resetDisplayOnNextDigit: true,
    isError: false
  };
}
