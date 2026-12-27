import type { Area, DateRangeMetadata } from "@shared/types";

export const AREAS_R2_CACHE_CONTROL = "public, max-age=3600, s-maxage=86400";
export const METADATA_R2_CACHE_CONTROL = "public, max-age=300, s-maxage=1800";

export function areasR2Key(): string {
  return "areas.json";
}

export function metadataR2Key(): string {
  return "metadata.json";
}

export async function putAreasToR2(bucket: R2Bucket, areas: Area[]): Promise<boolean> {
  if (areas.length === 0) return false;
  await bucket.put(areasR2Key(), JSON.stringify(areas), {
    httpMetadata: {
      contentType: "application/json; charset=utf-8",
      cacheControl: AREAS_R2_CACHE_CONTROL,
    },
  });
  return true;
}

export async function putMetadataToR2(
  bucket: R2Bucket,
  metadata: DateRangeMetadata
): Promise<boolean> {
  const hasAnyDate = Boolean(
    metadata.crowding_attendance.max_date || metadata.movements.max_date
  );
  if (!hasAnyDate) return false;
  await bucket.put(metadataR2Key(), JSON.stringify(metadata), {
    httpMetadata: {
      contentType: "application/json; charset=utf-8",
      cacheControl: METADATA_R2_CACHE_CONTROL,
    },
  });
  return true;
}
