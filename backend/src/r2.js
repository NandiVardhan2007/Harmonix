import {
  S3Client,
  PutObjectCommand,
  GetObjectCommand,
  DeleteObjectCommand,
  ListObjectsV2Command,
} from '@aws-sdk/client-s3';
import { getSignedUrl } from '@aws-sdk/s3-request-presigner';
import { config } from './config.js';

let s3Client = null;

export function isR2Configured() {
  return Boolean(
    config.r2AccessKeyId &&
      config.r2SecretAccessKey &&
      config.r2BucketName &&
      (config.r2AccountId || config.r2Endpoint),
  );
}

function getR2Client() {
  if (!isR2Configured()) return null;
  if (s3Client) return s3Client;
  const endpoint =
    config.r2Endpoint || `https://${config.r2AccountId}.r2.cloudflarestorage.com`;
  s3Client = new S3Client({
    region: 'auto',
    endpoint,
    credentials: {
      accessKeyId: config.r2AccessKeyId,
      secretAccessKey: config.r2SecretAccessKey,
    },
  });
  return s3Client;
}

export function getPublicFileUrl(key) {
  if (!key) return null;
  const cleanKey = String(key).replace(/^\/+/, '');
  if (config.r2PublicUrl) {
    return `${config.r2PublicUrl}/${cleanKey}`;
  }
  return `/api/v1/files/object/${encodeURIComponent(cleanKey)}`;
}

export async function uploadBufferToR2({ key, buffer, contentType = 'application/octet-stream', metadata = {} }) {
  const client = getR2Client();
  if (!client) {
    throw new Error('Cloudflare R2 is not configured (set R2_ACCOUNT_ID, R2_ACCESS_KEY_ID, R2_SECRET_ACCESS_KEY, R2_BUCKET_NAME)');
  }
  const cleanKey = String(key).replace(/^\/+/, '');
  await client.send(
    new PutObjectCommand({
      Bucket: config.r2BucketName,
      Key: cleanKey,
      Body: buffer,
      ContentType: contentType,
      Metadata: metadata,
    }),
  );
  return {
    key: cleanKey,
    url: getPublicFileUrl(cleanKey),
    size: buffer.length,
    contentType,
  };
}

export async function createPresignedUploadUrl({ key, contentType = 'application/octet-stream', expiresIn = 300 }) {
  const client = getR2Client();
  if (!client) {
    throw new Error('Cloudflare R2 is not configured');
  }
  const cleanKey = String(key).replace(/^\/+/, '');
  const command = new PutObjectCommand({
    Bucket: config.r2BucketName,
    Key: cleanKey,
    ContentType: contentType,
  });
  const uploadUrl = await getSignedUrl(client, command, { expiresIn });
  return {
    key: cleanKey,
    uploadUrl,
    publicUrl: getPublicFileUrl(cleanKey),
    expiresIn,
  };
}

export async function createPresignedDownloadUrl({ key, expiresIn = 3600 }) {
  const client = getR2Client();
  if (!client) {
    throw new Error('Cloudflare R2 is not configured');
  }
  const cleanKey = String(key).replace(/^\/+/, '');
  const command = new GetObjectCommand({
    Bucket: config.r2BucketName,
    Key: cleanKey,
  });
  return getSignedUrl(client, command, { expiresIn });
}

export async function deleteFromR2(key) {
  const client = getR2Client();
  if (!client) return false;
  const cleanKey = String(key).replace(/^\/+/, '');
  await client.send(
    new DeleteObjectCommand({
      Bucket: config.r2BucketName,
      Key: cleanKey,
    }),
  );
  return true;
}

export async function listR2Objects({ prefix = '', maxKeys = 100 } = {}) {
  const client = getR2Client();
  if (!client) return [];
  const res = await client.send(
    new ListObjectsV2Command({
      Bucket: config.r2BucketName,
      Prefix: prefix,
      MaxKeys: maxKeys,
    }),
  );
  return (res.Contents || []).map((obj) => ({
    key: obj.Key,
    size: obj.Size || 0,
    lastModified: obj.LastModified ? obj.LastModified.toISOString() : null,
    url: getPublicFileUrl(obj.Key),
  }));
}
