import { z } from "zod";

export const isPositive = (value: string) => /^\d+(?:\.\d+)?$/.test(value) && /[1-9]/.test(value);
export const isZero = (value: string) => /^0+(?:\.0+)?$/.test(value);

export const money = z.string().trim()
  .regex(/^\d{1,18}(?:\.\d{1,2})?$/, "Enter an amount with up to two decimal places.")
  .refine(isPositive, "Amount must be positive.");

export const tariffDecimal = z.string().trim()
  .regex(/^\d{1,14}(?:\.\d{1,6})?$/, "Enter a non-negative value with up to six decimal places.");

// Only for validated NUMERIC(20,2) amounts. Avoid floating-point comparisons and rounding.
export function cents(value: string): bigint {
  const [whole, fraction = ""] = value.split(".");
  return BigInt(whole + fraction.padEnd(2, "0"));
}

export function amountUpTo(max: string) {
  return money.refine((value) => !money.safeParse(value).success || cents(value) <= cents(max),
    `Amount cannot exceed ${max}.`);
}
