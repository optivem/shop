import { IsNumber, IsOptional, IsString } from 'class-validator';

export const PAYMENT_APPROVED = 'APPROVED';

// The payment provider's answer: APPROVED with a payment reference, or DECLINED with a reason.
// Only these fields are declared; anything else in the response is ignored.
export class PaymentPayResponse {
  @IsString()
  status!: string;

  @IsOptional()
  @IsString()
  paymentReference?: string | null;

  @IsOptional()
  @IsNumber()
  amount?: number | null;

  @IsOptional()
  @IsString()
  reason?: string | null;
}
