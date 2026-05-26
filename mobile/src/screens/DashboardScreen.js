import React, { useCallback, useEffect, useState } from 'react';
import { View, Text, FlatList, RefreshControl, TouchableOpacity, StyleSheet } from 'react-native';
import { useDispatch, useSelector } from 'react-redux';
import { fetchAccount, fetchBalance } from '../store/accountSlice';
import { fetchTransactions } from '../store/transactionSlice';
import { logout } from '../store/authSlice';
import { formatMoney, currencySymbol } from '../utils/currency';

export default function DashboardScreen({ navigation }) {
  const dispatch = useDispatch();
  const { account, balance } = useSelector((s) => s.account);
  const { list } = useSelector((s) => s.transactions);
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(async () => {
    await Promise.all([
      dispatch(fetchAccount()),
      dispatch(fetchBalance()),
      dispatch(fetchTransactions({ page: 0, size: 10 })),
    ]);
  }, [dispatch]);

  useEffect(() => { load(); }, [load]);

  const onRefresh = async () => {
    setRefreshing(true);
    await load();
    setRefreshing(false);
  };

  const recent = list?.content?.slice(0, 10) ?? [];
  const curr = account?.currency || 'USD';

  return (
    <FlatList
      contentContainerStyle={{ padding: 16 }}
      refreshControl={<RefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
      ListHeaderComponent={
        <>
          <View style={styles.card}>
            <Text style={styles.muted}>Balance</Text>
            <Text style={styles.balance}>
              {balance != null ? `${currencySymbol(curr)}${Number(balance).toFixed(2)}` : '—'}{' '}
              <Text style={styles.curr}>{curr}</Text>
            </Text>
          </View>
          <View style={styles.row}>
            <TouchableOpacity style={styles.btn} onPress={() => navigation.navigate('Send')}>
              <Text style={styles.btnText}>Send</Text>
            </TouchableOpacity>
            <TouchableOpacity style={[styles.btn, styles.btnSecondary]} onPress={() => navigation.navigate('History')}>
              <Text style={[styles.btnText, { color: '#111' }]}>History</Text>
            </TouchableOpacity>
          </View>
          <Text style={styles.section}>Recent transactions</Text>
        </>
      }
      data={recent}
      keyExtractor={(t) => t.id}
      renderItem={({ item: t }) => (
        <TouchableOpacity style={styles.row2} onPress={() => navigation.navigate('TransactionDetail', { id: t.id })}>
          <View style={{ flex: 1 }}>
            <Text style={styles.txDesc}>{t.description || '—'}</Text>
            <Text style={styles.muted}>{new Date(t.createdAt).toLocaleString()}</Text>
          </View>
          <View style={{ alignItems: 'flex-end' }}>
            <Text style={styles.txAmount}>{formatMoney(t.amount, t.currency)}</Text>
            <Text style={[styles.muted, t.status === 'FLAGGED' ? { color: '#92400e' } : null]}>{t.status}</Text>
          </View>
        </TouchableOpacity>
      )}
      ListFooterComponent={
        <TouchableOpacity onPress={() => dispatch(logout())} style={{ marginTop: 24, alignItems: 'center' }}>
          <Text style={{ color: '#b91c1c' }}>Sign out</Text>
        </TouchableOpacity>
      }
    />
  );
}

const styles = StyleSheet.create({
  card: { backgroundColor: '#fff', borderRadius: 12, padding: 18, marginBottom: 12 },
  muted: { color: '#666', fontSize: 12 },
  balance: { fontSize: 32, fontWeight: '700', marginTop: 4 },
  curr: { color: '#888', fontSize: 16 },
  row: { flexDirection: 'row', gap: 10, marginBottom: 16 },
  btn: { backgroundColor: '#111', padding: 12, borderRadius: 8, flex: 1, alignItems: 'center' },
  btnSecondary: { backgroundColor: '#fff', borderWidth: 1, borderColor: '#ddd' },
  btnText: { color: '#fff', fontWeight: '600' },
  section: { fontSize: 16, fontWeight: '600', marginVertical: 8 },
  row2: { backgroundColor: '#fff', padding: 14, borderRadius: 10, marginBottom: 8, flexDirection: 'row' },
  txDesc: { fontSize: 14, color: '#111' },
  txAmount: { fontSize: 14, fontWeight: '600' },
});
