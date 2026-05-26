import React, { useEffect, useState } from 'react';
import { View, Text, TextInput, TouchableOpacity, Modal, ActivityIndicator, StyleSheet, ScrollView } from 'react-native';
import { useDispatch, useSelector } from 'react-redux';
import { createTransfer, clearTransferState } from '../store/transactionSlice';
import { fetchBalance } from '../store/accountSlice';
import { CURRENCIES, currencySymbol, formatMoney } from '../utils/currency';
import api from '../services/api';

export default function SendMoneyScreen({ navigation }) {
  const dispatch = useDispatch();
  const { account, balance } = useSelector((s) => s.account);
  const { transfer } = useSelector((s) => s.transactions);
  const accountCurrency = account?.currency || 'USD';
  const [recipient, setRecipient] = useState('');
  const [amount, setAmount] = useState('');
  const [currency, setCurrency] = useState(accountCurrency);
  const [description, setDescription] = useState('');
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [rates, setRates] = useState(null);
  const [error, setError] = useState(null);

  useEffect(() => () => dispatch(clearTransferState()), [dispatch]);
  useEffect(() => {
    api.get('/api/exchange-rates').then((r) => setRates(r.data.rates)).catch(() => {});
  }, []);

  const preview = (() => {
    if (!rates || !amount || currency === accountCurrency) return null;
    const from = rates[currency]; const to = rates[accountCurrency];
    if (!from || !to) return null;
    return (parseFloat(amount) / Number(from)) * Number(to);
  })();

  const onContinue = () => {
    setError(null);
    if (!recipient.includes('@')) return setError('Enter a valid email');
    const amt = parseFloat(amount);
    if (!amt || amt <= 0) return setError('Amount must be positive');
    const debit = preview != null ? preview : amt;
    if (balance != null && debit > parseFloat(balance)) return setError('Amount exceeds your balance');
    setConfirmOpen(true);
  };

  const confirm = async () => {
    const r = await dispatch(createTransfer({ recipientEmail: recipient, amount: parseFloat(amount), currency, description }));
    setConfirmOpen(false);
    if (r.meta.requestStatus === 'fulfilled') {
      dispatch(fetchBalance());
      navigation.replace('TransactionDetail', { id: r.payload.id });
    }
  };

  return (
    <ScrollView contentContainerStyle={{ padding: 16 }}>
      <View style={styles.card}>
        <Text style={styles.label}>Recipient email</Text>
        <TextInput style={styles.input} keyboardType="email-address" autoCapitalize="none" value={recipient} onChangeText={setRecipient} />
        <Text style={styles.label}>Amount</Text>
        <TextInput style={styles.input} keyboardType="decimal-pad" value={amount} onChangeText={setAmount} />
        <Text style={styles.label}>Currency</Text>
        <View style={styles.chipsRow}>
          {CURRENCIES.map((c) => (
            <TouchableOpacity key={c}
              style={[styles.chip, currency === c ? styles.chipActive : null]}
              onPress={() => setCurrency(c)}>
              <Text style={currency === c ? styles.chipActiveText : styles.chipText}>{c}</Text>
            </TouchableOpacity>
          ))}
        </View>
        {preview != null && (
          <Text style={styles.muted}>
            You send {currencySymbol(currency)}{Number(amount).toFixed(2)} {currency} →
            {' '}your account will be debited {formatMoney(preview, accountCurrency)}
          </Text>
        )}
        <Text style={styles.label}>Description (optional)</Text>
        <TextInput style={styles.input} value={description} onChangeText={setDescription} />
        {error ? <Text style={styles.error}>{error}</Text> : null}
        {transfer.error ? <Text style={styles.error}>{transfer.error}</Text> : null}
        <TouchableOpacity style={styles.btn} onPress={onContinue}>
          <Text style={styles.btnText}>Continue</Text>
        </TouchableOpacity>
      </View>

      <Modal visible={confirmOpen} transparent animationType="fade">
        <View style={styles.modalBg}>
          <View style={styles.modal}>
            <Text style={styles.modalTitle}>Confirm transfer</Text>
            <Text style={styles.muted}>To</Text>
            <Text style={styles.value}>{recipient}</Text>
            <Text style={styles.muted}>Amount</Text>
            <Text style={styles.value}>{currencySymbol(currency)}{Number(amount).toFixed(2)} {currency}</Text>
            {preview != null && <Text style={styles.muted}>Debits {formatMoney(preview, accountCurrency)}</Text>}
            <View style={{ flexDirection: 'row', gap: 10, marginTop: 16 }}>
              <TouchableOpacity style={[styles.btn, styles.btnSecondary]} onPress={() => setConfirmOpen(false)}>
                <Text style={[styles.btnText, { color: '#111' }]}>Cancel</Text>
              </TouchableOpacity>
              <TouchableOpacity style={styles.btn} onPress={confirm} disabled={transfer.loading}>
                {transfer.loading ? <ActivityIndicator color="#fff" /> : <Text style={styles.btnText}>Confirm</Text>}
              </TouchableOpacity>
            </View>
          </View>
        </View>
      </Modal>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  card: { backgroundColor: '#fff', borderRadius: 12, padding: 18 },
  label: { color: '#666', fontSize: 12, marginBottom: 4 },
  input: { borderWidth: 1, borderColor: '#ddd', borderRadius: 8, padding: 12, marginBottom: 14, fontSize: 15 },
  chipsRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6, marginBottom: 14 },
  chip: { borderWidth: 1, borderColor: '#ddd', borderRadius: 16, paddingVertical: 6, paddingHorizontal: 10 },
  chipActive: { backgroundColor: '#111', borderColor: '#111' },
  chipText: { color: '#111', fontSize: 12 },
  chipActiveText: { color: '#fff', fontSize: 12, fontWeight: '600' },
  muted: { color: '#666', fontSize: 12, marginBottom: 12 },
  error: { color: '#b91c1c', marginBottom: 8 },
  btn: { backgroundColor: '#111', padding: 12, borderRadius: 8, alignItems: 'center', flex: 1 },
  btnSecondary: { backgroundColor: '#fff', borderWidth: 1, borderColor: '#ddd' },
  btnText: { color: '#fff', fontWeight: '600' },
  modalBg: { flex: 1, backgroundColor: 'rgba(0,0,0,0.5)', justifyContent: 'center', padding: 24 },
  modal: { backgroundColor: '#fff', borderRadius: 12, padding: 20 },
  modalTitle: { fontSize: 18, fontWeight: '700', marginBottom: 12 },
  value: { fontSize: 16, fontWeight: '600', marginBottom: 10 },
});
