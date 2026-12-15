import {
  type ArgumentsHost,
  Catch,
  type ExceptionFilter,
  HttpException,
  HttpStatus,
  Logger,
} from '@nestjs/common';
import type { Response } from 'express';

// Every error leaves the server as { "error": "CODE", "message": "…" } (ARCHITECTURE section 10).
// The phone shows its own text for each code, in English or Bangla; `message` is for logs and tests.

export const ERROR_CODES = [
  // Refusals an op can get (also used by the plain endpoints).
  'FORBIDDEN',
  'AFTER_CUTOFF',
  'MONTH_CLOSED',
  'OUT_OF_RANGE',
  'NOT_PRESENT',
  'NOT_FOUND',
  'INVALID',
  'NOT_PENDING',
  'MEAL_TYPE_OFF',
  'MESS_FULL',
  'CONFLICT',
  'OP_ID_REUSED',
  // Plain endpoints only.
  'UNAUTHORIZED',
  'OWNER_MUST_TRANSFER',
  'NEEDS_ACCOUNT',
  'RATE_LIMITED',
  'INTERNAL',
] as const;
export type ErrorCode = (typeof ERROR_CODES)[number];

const STATUS: Record<ErrorCode, number> = {
  FORBIDDEN: 403,
  AFTER_CUTOFF: 409,
  MONTH_CLOSED: 409,
  OUT_OF_RANGE: 400,
  NOT_PRESENT: 409,
  NOT_FOUND: 404,
  INVALID: 400,
  NOT_PENDING: 409,
  MEAL_TYPE_OFF: 409,
  MESS_FULL: 409,
  CONFLICT: 409,
  OP_ID_REUSED: 409,
  UNAUTHORIZED: 401,
  OWNER_MUST_TRANSFER: 409,
  NEEDS_ACCOUNT: 409,
  RATE_LIMITED: 429,
  INTERNAL: 500,
};

export class AppError extends Error {
  constructor(
    readonly code: ErrorCode,
    message: string,
  ) {
    super(message);
  }
  get status(): number {
    return STATUS[this.code];
  }
}

export const forbidden = (message = 'Your role does not allow this.') => new AppError('FORBIDDEN', message);
export const notFound = (what: string) => new AppError('NOT_FOUND', `${what} not found.`);
export const invalid = (message: string) => new AppError('INVALID', message);

const FROM_STATUS: Partial<Record<number, ErrorCode>> = {
  400: 'INVALID',
  401: 'UNAUTHORIZED',
  403: 'FORBIDDEN',
  404: 'NOT_FOUND',
  409: 'CONFLICT',
  413: 'INVALID',
  429: 'RATE_LIMITED',
};

@Catch()
export class ErrorFilter implements ExceptionFilter {
  private readonly log = new Logger('Error');

  catch(exception: unknown, host: ArgumentsHost): void {
    const res = host.switchToHttp().getResponse<Response>();
    if (exception instanceof AppError) {
      res.status(exception.status).json({ error: exception.code, message: exception.message });
      return;
    }
    if (exception instanceof HttpException) {
      const status = exception.getStatus();
      const body = exception.getResponse();
      const message =
        typeof body === 'object' && body !== null && 'message' in body
          ? String((body as { message: unknown }).message)
          : exception.message;
      res.status(status).json({ error: FROM_STATUS[status] ?? 'INVALID', message });
      return;
    }
    // A bug or the database being down. The request body is never logged.
    this.log.error(exception instanceof Error ? (exception.stack ?? exception.message) : String(exception));
    res
      .status(HttpStatus.INTERNAL_SERVER_ERROR)
      .json({ error: 'INTERNAL', message: 'Something went wrong on the server.' });
  }
}
