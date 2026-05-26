import * as SecureStore from 'expo-secure-store';
import { Platform } from 'react-native';

/**
 * Cross-platform secure storage. On native (iOS/Android) uses expo-secure-store;
 * on web (where SecureStore is a no-op) falls back to localStorage.
 */
const isNative = Platform.OS === 'ios' || Platform.OS === 'android';

export async function setItem(key, value) {
  if (value == null) return removeItem(key);
  if (isNative) return SecureStore.setItemAsync(key, String(value));
  if (typeof window !== 'undefined') window.localStorage.setItem(key, String(value));
}

export async function getItem(key) {
  if (isNative) return SecureStore.getItemAsync(key);
  if (typeof window !== 'undefined') return window.localStorage.getItem(key);
  return null;
}

export async function removeItem(key) {
  if (isNative) return SecureStore.deleteItemAsync(key);
  if (typeof window !== 'undefined') window.localStorage.removeItem(key);
}
