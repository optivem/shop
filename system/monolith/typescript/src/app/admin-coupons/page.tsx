import { getCurrentTime } from "@/lib/external";
import { AdminCoupons } from "./AdminCouponsView";

// Read the Clock on every request, never at build time.
export const dynamic = "force-dynamic";

/** `/admin-coupons` (admins only, see lib/auth/policy): the coupon Status column goes by the Clock, read as the page renders. */
export default async function AdminCouponsPage() {
  return <AdminCoupons clockNow={await readClockNow()} />;
}

/** The Clock's time, or null when it can't be reached: the page still opens and the status uses the browser's time. */
async function readClockNow(): Promise<string | null> {
  try {
    return (await getCurrentTime()).toISOString();
  } catch {
    return null;
  }
}
