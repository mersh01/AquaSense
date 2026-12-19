import { z } from "zod";

// Match NUMERIC(20,4) and keep the original digits through submission.
export const stockQuantity = z.string().trim().regex(
  /^\d{1,16}(?:\.\d{1,4})?$/,
  "Enter a non-negative quantity with up to 16 whole digits and four decimal places.",
);
