import React, { useEffect } from 'react';
import { View, Text, ScrollView, TouchableOpacity, Linking, StyleSheet, ActivityIndicator } from 'react-native';
import Constants from 'expo-constants';
import { useDispatch, useSelector } from 'react-redux';
import { fetchTransactionDetail } from '../store/transactionSlice';
import { formatMoney } from '../utils/currency';

const baseURL =
  Constants.expoConfig?.extra?.apiBaseUrl ||
  Constants.manifest?.extra?.apiBaseUrl ||
  'http://localhost:8080';

export default function TransactionDetailScreen({ route }) {
  const { id } = route.params;
  const dispatch = useDispatch();
  const detail = useSelector((s) => s.transactions.detail);
  const token = useSelector((s) => s.auth.token);

  useEffect(() => { dispatch(fetchTransactionDetail(id)); }, [dispatch, id]);

  if (!detail || detail.transaction.id !== id) {
    return <View style={styles.center}><ActivityIndicator /></View>;
  }

  const { transaction: t, ledgerEntries } = detail;
  const originalDiffers = t.originalCurrency && t.originalCurrency !== t.currency;

  // Opens the PDF endpoint in the system browser. The web view will forward the
  // JWT via the standard Authorization header for browsers that allow it; on iOS
  // / Android the browser pops the user back into the app with the PDF in-tray.
  const openReceipt = () => {
    const url = `${baseURL}/api/transactions/${id}/export?token=${encodeURIComponent(token || '')}`;
    Linking.openURL(url);
  };

  return (
    <ScrollView contentContainerStyle={{ padding: 16 }}>
      {t.status === 'FLAGGED' && (
        <View style={styles.warn}>
          <Text style={{ fontWeight: '700', color: '#92400e' }}>⚠ Flagged for review</Text>
          <Text style={{ color: '#92400e', marginTop: 4 }}>{t.fraudReason}</Text>
          {t.fraudScore != null && <Text style={{ color: '#92400e', marginTop: 2 }}>Risk: {t.fraudScore.toFixed(2)}</Text>}
        </View>
      )}
      <View style={styles.card}>
        <Text style={styles.muted}>Transaction</Text>
        <Text style={styles.txId}>{t.id}</Text>
        <Text style={styles.amount}>{formatMoney(t.amount, t.currency)}</Text>
        {originalDiffers && <Text style={styles.muted}>Originally {formatMoney(t.originalAmount, t.originalCurrency)}</Text>}
        <Text style={styles.muted}>{new Date(t.createdAt).toLocaleString()}</Text>
        <Text style={styles.status}>{t.status}</Text>
        {t.description ? <Text style={{ marginTop: 8 }}>{t.description}</Text> : null}
        <TouchableOpacity style={styles.btn} onPress={openReceipt}>
          <Text style={styles.btnText}>Download Receipt</Text>
        </TouchableOpacity>
      </View>
      <View style={styles.card}>
        <Text style={styles.h3}>Ledger entries</Text>
        {ledgerEntries.map((e) => (
          <View key={e.id} style={styles.entryRow}>
            <Text style={styles.entryDir}>{e.direction}</Text>
            <Text style={styles.muted} numberOfLines={1}>{e.accountId}</Text>
            <Text>{formatMoney(e.amount, t.currency)}</Text>
            <Text style={styles.muted}>after {formatMoney(e.balanceAfter, t.currency)}</Text>
          </View>
        ))}
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  center: { flex: 1, justifyContent: 'center', alignItems: 'center' },
  card: { backgroundColor: '#fff', borderRadius: 12, padding: 18, marginBottom: 12 },
  muted: { color: '#666', fontSize: 12, marginTop: 4 },
  txId: { fontFamily: 'monospace', fontSize: 12, marginBottom: 8 },
  amount: { fontSize: 28, fontWeight: '700' },
  status: { marginTop: 6, fontWeight: '600', color: '#0a7c3a' },
  h3: { fontWeight: '700', marginBottom: 8 },
  entryRow: { borderBottomColor: '#eee', borderBottomWidth: 1, paddingVertical: 8 },
  entryDir: { fontWeight: '600' },
  btn: { backgroundColor: '#111', padding: 12, borderRadius: 8, marginTop: 12, alignItems: 'center' },
  btnText: { color: '#fff', fontWeight: '600' },
  warn: { backgroundColor: '#fef9c3', borderColor: '#facc15', borderWidth: 1, borderRadius: 8, padding: 12, marginBottom: 12 },
});
