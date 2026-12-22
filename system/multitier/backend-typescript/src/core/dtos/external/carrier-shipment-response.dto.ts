import {
  IsEnum,
  IsOptional,
  IsString,
  Matches,
  MaxLength,
} from 'class-validator';

/** Where a shipment is, as the carrier reports it. */
export enum CarrierShipmentStatus {
  IN_TRANSIT = 'IN_TRANSIT',
  DELIVERED = 'DELIVERED',
}

// The column that stores it holds no more.
const MAX_TRACKING_NUMBER_LENGTH = 255;

// The carrier's answer to a new shipment, which always has a tracking number. Only these fields are
// declared; anything else in the response is ignored.
export class CarrierCreateShipmentResponse {
  @IsString()
  @Matches(/\S/, { message: 'trackingNumber must not be blank' })
  @MaxLength(MAX_TRACKING_NUMBER_LENGTH)
  trackingNumber!: string;

  @IsOptional()
  @IsEnum(CarrierShipmentStatus)
  status?: CarrierShipmentStatus | null;
}

// A shipment as the carrier reports it now, which always has a status.
export class CarrierGetShipmentResponse {
  @IsOptional()
  @IsString()
  trackingNumber?: string | null;

  @IsEnum(CarrierShipmentStatus)
  status!: CarrierShipmentStatus;
}
