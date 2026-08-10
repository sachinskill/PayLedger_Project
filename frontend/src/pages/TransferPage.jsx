import React, { useState, useEffect } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import * as z from 'zod';
import { useNavigate } from 'react-router-dom';
import * as txApi from '../api/transactions';
import ErrorAlert from '../components/ErrorAlert';

const transferSchema = z
  .object({
    toWalletId: z.string().optional(),
    toEmail: z.string().optional(),
    amount: z.coerce.number().multipleOf(0.01, 'Maximum 2 decimal places').positive('Amount must be greater than 0'),
  })
  .refine(
    (data) => {
      const hasWalletId = data.toWalletId && data.toWalletId.trim() !== '';
      const hasEmail = data.toEmail && data.toEmail.trim() !== '';
      return hasWalletId || hasEmail;
    },
    {
      message: 'Either recipient Wallet ID or Email must be specified',
      path: ['toWalletId'],
    }
  )
  .refine(
    (data) => {
      if (data.toEmail && data.toEmail.trim() !== '') {
        return z.string().email().safeParse(data.toEmail).success;
      }
      return true;
    },
    {
      message: 'Invalid email format',
      path: ['toEmail'],
    }
  );

const TransferPage = () => {
  const navigate = useNavigate();
  const [idempotencyKey, setIdempotencyKey] = useState('');
  const [backendError, setBackendError] = useState(null);
  const [successMessage, setSuccessMessage] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  const {
    register,
    handleSubmit,
    watch,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(transferSchema),
    defaultValues: {
      toWalletId: '',
      toEmail: '',
      amount: '',
    },
  });

  // Watch input fields to update the idempotency key on changes
  const toWalletIdVal = watch('toWalletId');
  const toEmailVal = watch('toEmail');
  const amountVal = watch('amount');

  // Set initial key on mount
  useEffect(() => {
    setIdempotencyKey(crypto.randomUUID());
  }, []);

  // Update idempotency key whenever inputs change
  useEffect(() => {
    if (idempotencyKey) {
      setIdempotencyKey(crypto.randomUUID());
    }
  }, [toWalletIdVal, toEmailVal, amountVal]);

  const onSubmit = async (data) => {
    setBackendError(null);
    setSuccessMessage(null);
    setSubmitting(true);

    // Prepare payload
    const payload = {
      amount: data.amount,
      toWalletId: data.toWalletId && data.toWalletId.trim() !== '' ? data.toWalletId.trim() : null,
      toEmail: data.toEmail && data.toEmail.trim() !== '' ? data.toEmail.trim() : null,
    };

    try {
      await txApi.transfer(idempotencyKey, payload);
      setSuccessMessage('Transfer completed successfully!');
      setTimeout(() => {
        navigate('/');
      }, 2000);
    } catch (err) {
      setBackendError(err);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="space-y-6 max-w-xl mx-auto">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Transfer Funds</h1>
      </div>

      {backendError && <ErrorAlert error={backendError} />}

      {successMessage && (
        <div className="rounded-md bg-emerald-50 p-4 border border-emerald-200">
          <div className="flex">
            <div className="flex-shrink-0">
              <svg className="h-5 w-5 text-emerald-400" viewBox="0 0 20 20" fill="currentColor">
                <path fillRule="evenodd" d="M10 18a8 8 0 100-16 8 8 0 000 16zm3.707-9.293a1 1 0 00-1.414-1.414L9 10.586 7.707 9.293a1 1 0 00-1.414 1.414l2 2a1 1 0 001.414 0l4-4z" clipRule="evenodd" />
              </svg>
            </div>
            <div className="ml-3">
              <p className="text-sm font-semibold text-emerald-800">{successMessage}</p>
            </div>
          </div>
        </div>
      )}

      <div className="rounded-lg border border-slate-200 bg-white p-6 shadow-sm">
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-5">
          {/* Recipient Wallet ID */}
          <div>
            <label htmlFor="toWalletId" className="block text-sm font-medium leading-6 text-slate-600">
              Recipient Wallet ID (UUID)
            </label>
            <input
              id="toWalletId"
              type="text"
              {...register('toWalletId')}
              className="mt-1 block w-full rounded-md border border-slate-300 px-3 py-1.5 text-sm shadow-sm focus:border-slate-500 focus:outline-none focus:ring-1 focus:ring-slate-500"
              placeholder="e.g. 550e8400-e29b-41d4-a716-446655440000"
            />
            {errors.toWalletId && (
              <p className="mt-1 text-xs font-semibold text-rose-600">{errors.toWalletId.message}</p>
            )}
          </div>

          <div className="relative flex py-2 items-center justify-center">
            <div className="flex-grow border-t border-slate-200"></div>
            <span className="flex-shrink mx-4 text-xs uppercase tracking-wider text-slate-400 font-bold bg-white px-2">OR</span>
            <div className="flex-grow border-t border-slate-200"></div>
          </div>

          {/* Recipient Email */}
          <div>
            <label htmlFor="toEmail" className="block text-sm font-medium leading-6 text-slate-600">
              Recipient Email Address
            </label>
            <input
              id="toEmail"
              type="text"
              {...register('toEmail')}
              className="mt-1 block w-full rounded-md border border-slate-300 px-3 py-1.5 text-sm shadow-sm focus:border-slate-500 focus:outline-none focus:ring-1 focus:ring-slate-500"
              placeholder="e.g. receiver@payledger.com"
            />
            {errors.toEmail && (
              <p className="mt-1 text-xs font-semibold text-rose-600">{errors.toEmail.message}</p>
            )}
          </div>

          {/* Amount */}
          <div className="border-t border-slate-100 pt-4">
            <label htmlFor="amount" className="block text-sm font-medium leading-6 text-slate-600">
              Transfer Amount (INR)
            </label>
            <div className="relative mt-1 rounded-md shadow-sm">
              <div className="pointer-events-none absolute inset-y-0 left-0 flex items-center pl-3">
                <span className="text-slate-500 sm:text-sm">₹</span>
              </div>
              <input
                id="amount"
                type="number"
                step="0.01"
                {...register('amount')}
                className="block w-full rounded-md border border-slate-300 pl-7 pr-3 py-1.5 text-sm focus:border-slate-500 focus:outline-none focus:ring-1 focus:ring-slate-500"
                placeholder="0.00"
              />
            </div>
            {errors.amount && (
              <p className="mt-1 text-xs font-semibold text-rose-600">{errors.amount.message}</p>
            )}
          </div>

          {/* Idempotency Key Info (Visible for educational/interview portfolio purposes) */}
          <div className="rounded bg-slate-50 p-3 border border-slate-200 text-xs text-slate-500 font-mono space-y-1">
            <p className="font-semibold uppercase tracking-wider text-slate-400">Idempotency Key (UUID)</p>
            <p className="break-all">{idempotencyKey || 'Generating...'}</p>
          </div>

          <div>
            <button
              type="submit"
              disabled={submitting || successMessage}
              className="flex w-full justify-center rounded-md bg-slate-600 px-3 py-2 text-sm font-semibold text-white shadow-sm hover:bg-slate-500 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-slate-600 disabled:opacity-50"
            >
              {submitting ? 'Executing Transfer...' : 'Confirm and Transfer'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};

export default TransferPage;
