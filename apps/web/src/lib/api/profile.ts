import { apiRequest } from "./http";

export type UserProfile = {
  id: string;
  identityProviderId: string;
  email: string | null;
  fullName: string | null;
  status: string;
  preferredLanguage: string | null;
};

export function fetchCurrentUserProfile() {
  return apiRequest<UserProfile>("users/me");
}

export function savePreferredLanguage(preferredLanguage: string) {
  return apiRequest<UserProfile>("users/me", {
    method: "PATCH",
    body: JSON.stringify({ preferredLanguage }),
  });
}
