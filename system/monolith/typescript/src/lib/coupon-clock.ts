import { getCurrentTime } from '@/lib/external';

/** The Clock's time; this server's own when the Clock can't be reached, as the coupon page falls back to the browser's. */
export async function clockNowOrOwn(): Promise<Date> {
  try {
    return await getCurrentTime();
  } catch {
    return new Date();
  }
}
