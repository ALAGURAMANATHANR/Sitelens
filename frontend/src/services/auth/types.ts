export interface AuthUser {
  id: string;
  email: string;
  createdAt: string | null;
}

export interface TokenResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: AuthUser;
}

export interface MessageResponse {
  message: string;
}
