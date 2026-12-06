import { useState, type FormEvent } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { Button } from '../../components/ui/button';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { isApiError } from '../../services/api/errors';
import { useAuth } from '../../state/auth/AuthProvider';
import { AuthShell } from './LoginPage';

export function VerifyEmailPage(): JSX.Element {
  const { verifyEmail, resendVerification } = useAuth();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const [email, setEmail] = useState(params.get('email') ?? '');
  const [code, setCode] = useState('');
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    setError(null);
    setMessage(null);
    setSubmitting(true);
    try {
      await verifyEmail(email, code);
      navigate(`/login?email=${encodeURIComponent(email.trim())}`, { replace: true });
    } catch (err) {
      setError(isApiError(err) ? err.message : 'Could not verify email.');
    } finally {
      setSubmitting(false);
    }
  };

  const onResend = async () => {
    setError(null);
    setMessage(null);
    try {
      const text = await resendVerification(email);
      setMessage(text);
    } catch (err) {
      setError(isApiError(err) ? err.message : 'Could not resend the code.');
    }
  };

  return (
    <AuthShell title="Verify email" subtitle="Enter the 4-digit code we sent after registration.">
      <form onSubmit={onSubmit} className="space-y-4" noValidate>
        <div className="space-y-2">
          <Label htmlFor="verify-email">Email</Label>
          <Input
            id="verify-email"
            type="email"
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
        </div>
        <div className="space-y-2">
          <Label htmlFor="verify-code">Verification code</Label>
          <Input
            id="verify-code"
            inputMode="numeric"
            autoComplete="one-time-code"
            value={code}
            onChange={(e) => setCode(e.target.value)}
            required
            maxLength={8}
          />
        </div>
        {error && (
          <p className="text-sm font-medium text-danger" role="alert">
            {error}
          </p>
        )}
        {message && (
          <p className="text-sm text-muted" role="status">
            {message}
          </p>
        )}
        <Button type="submit" variant="brand" className="w-full" disabled={submitting} loading={submitting}>
          Verify and continue
        </Button>
        <Button type="button" variant="ghost" className="w-full" onClick={onResend} disabled={!email.trim()}>
          Resend code
        </Button>
      </form>
      <p className="mt-6 text-center text-sm text-muted">
        <Link className="font-semibold text-primary hover:underline" to="/login">
          Back to sign in
        </Link>
      </p>
    </AuthShell>
  );
}
