import React from 'react';

const ErrorAlert = ({ error }) => {
  if (!error) return null;

  let message = 'An unexpected error occurred.';
  let code = null;

  if (typeof error === 'string') {
    message = error;
  } else if (error.response && error.response.data) {
    const data = error.response.data;
    message = data.message || data.error || message;
    code = data.errorCode || null;
  } else if (error.message) {
    message = error.message;
  }

  return (
    <div className="rounded-md bg-red-50 p-4 border border-red-200">
      <div className="flex">
        <div className="flex-shrink-0">
          <svg className="h-5 w-5 text-red-400" viewBox="0 0 20 20" fill="currentColor">
            <path fillRule="evenodd" d="M10 18a8 8 0 100-16 8 8 0 000 16zM8.707 7.293a1 1 0 00-1.414 1.414L8.586 10l-1.293 1.293a1 1 0 101.414 1.414L10 11.414l1.293 1.293a1 1 0 001.414-1.414L11.414 10l1.293-1.293a1 1 0 00-1.414-1.414L10 8.586 8.707 7.293z" clipRule="evenodd" />
          </svg>
        </div>
        <div className="ml-3">
          <h3 className="text-sm font-medium text-red-800">
            {code ? `${code}: ` : ''}{message}
          </h3>
        </div>
      </div>
    </div>
  );
};

export default ErrorAlert;
