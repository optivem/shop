import { getCurrentTime } from '@/lib/external';
import { logger } from '@/lib/logger';

/** The Clock's time; this server's own when the Clock can't be reached, as the coupon page falls back to the browser's. */
export async function clockNowOrOwn(): Promise<Date> {
  try {
    return await getCurrentTime();
  } catch (error) {
    logger.warn("Coupon status: the Clock is unreachable, using the server's time", error);
    return new Date();
  }
}
