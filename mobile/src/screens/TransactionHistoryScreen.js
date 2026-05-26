import React, { useEffect, useState } from 'react';
import { View, Text, TextInput, FlatList, TouchableOpacity, ActivityIndicator, StyleSheet } from 'react-native';
import { useDispatch, useSelector } from 'react-redux';
import { fetchTransactions, searchTransactions, clearSearch } from '../store/transactionSlice';
import { formatMoney } from '../utils/currency';

export default function TransactionHistoryScreen({ navigation }) {
  const dispatch = useDispatch();
  const { list, search } = useSelector((s) => s.transactions);
  const [query, setQuery] = useState('');

  useEffect(() => {
    if (!search.results) dispatch(fetchTransactions({ page: 0, size: 20 }));
  }, [dispatch, search.results]);

  const onSearch = () => {
    if (!query.trim()) {
      dispatch(clearSearch());
      dispatch(fetchTransactions({ page: 0, size: 20 }));
    } else {
      dispatch(searchTransactions({ query, page: 0, size: 20 }));
    }
  };

  const onClear = () => {
    setQuery('');
    dispatch(clearSearch());
    dispatch(fetchTransactions({ page: 0, size: 20 }));
  };

  const activePage = search.results ?? list;
  const rows = activePage?.content ?? [];

  return (
    <View style={{ flex: 1, padding: 16 }}>
      <View style={styles.searchRow}>
        <TextInput
          style={styles.input}
          placeholder='e.g. "transfers over $100 last week"'
          value={query}
          onChangeText={setQuery}
        />
        <TouchableOpacity style={styles.btn} onPress={onSearch}>
          <Text style={styles.btnText}>Search</Text>
        </TouchableOpacity>
      </View>
      {search.loading && (
        <View style={{ marginVertical: 6, flexDirection: 'row', alignItems: 'center' }}>
          <ActivityIndicator />
          <Text style={{ marginLeft: 6, color: '#666' }}>Searching with AI…</Text>
        </View>
      )}
      {search.parsedFilters?.chips?.length > 0 && (
        <View style={styles.chipsRow}>
          {search.parsedFilters.chips.map((c, i) => <Text key={i} style={styles.chip}>{c}</Text>)}
          <TouchableOpacity onPress={onClear}><Text style={styles.clear}>Clear</Text></TouchableOpacity>
        </View>
      )}
      <FlatList
        data={rows}
        keyExtractor={(t) => t.id}
        renderItem={({ item: t }) => {
          const showOriginal = t.originalCurrency && t.originalCurrency !== t.currency;
          return (
            <TouchableOpacity
              style={styles.row}
              onPress={() => navigation.navigate('TransactionDetail', { id: t.id })}>
              <View style={{ flex: 1 }}>
                <Text style={{ fontSize: 14 }}>{t.description || '—'}</Text>
                <Text style={styles.muted}>{new Date(t.createdAt).toLocaleString()}</Text>
              </View>
              <View style={{ alignItems: 'flex-end' }}>
                <Text style={{ fontWeight: '600' }}>{formatMoney(t.amount, t.currency)}</Text>
                {showOriginal && (
                  <Text style={styles.muted}>({formatMoney(t.originalAmount, t.originalCurrency)})</Text>
                )}
                <Text style={[styles.muted, t.status === 'FLAGGED' ? { color: '#92400e' } : null]}>{t.status}</Text>
              </View>
            </TouchableOpacity>
          );
        }}
        ListEmptyComponent={<Text style={styles.muted}>No results.</Text>}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  searchRow: { flexDirection: 'row', gap: 8, marginBottom: 12 },
  input: { flex: 1, borderWidth: 1, borderColor: '#ddd', borderRadius: 8, padding: 10, fontSize: 14, backgroundColor: '#fff' },
  btn: { backgroundColor: '#111', borderRadius: 8, paddingHorizontal: 14, justifyContent: 'center' },
  btnText: { color: '#fff', fontWeight: '600' },
  chipsRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6, marginBottom: 8, alignItems: 'center' },
  chip: { backgroundColor: '#e0e7ff', color: '#3730a3', paddingHorizontal: 8, paddingVertical: 3, borderRadius: 12, fontSize: 12 },
  clear: { color: '#2563eb', fontSize: 12, marginLeft: 4 },
  row: { backgroundColor: '#fff', padding: 14, borderRadius: 10, marginBottom: 8, flexDirection: 'row' },
  muted: { color: '#666', fontSize: 12 },
});
