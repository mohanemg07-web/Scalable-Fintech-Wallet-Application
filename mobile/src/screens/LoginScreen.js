import React, { useState } from 'react';
import { View, Text, TextInput, TouchableOpacity, ActivityIndicator, StyleSheet, KeyboardAvoidingView, Platform } from 'react-native';
import { useDispatch, useSelector } from 'react-redux';
import { loginThunk, registerThunk } from '../store/authSlice';

export default function LoginScreen() {
  const [mode, setMode] = useState('login');
  const [email, setEmail] = useState('');
  const [name, setName] = useState('');
  const [password, setPassword] = useState('');
  const dispatch = useDispatch();
  const auth = useSelector((s) => s.auth);

  const submit = () => {
    if (mode === 'login') dispatch(loginThunk({ email, password }));
    else dispatch(registerThunk({ email, name, password }));
  };

  return (
    <KeyboardAvoidingView style={styles.wrap} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
      <Text style={styles.brand}>Fintech Wallet</Text>
      <Text style={styles.heading}>{mode === 'login' ? 'Sign in' : 'Create account'}</Text>
      <View style={styles.card}>
        <Text style={styles.label}>Email</Text>
        <TextInput style={styles.input} keyboardType="email-address" autoCapitalize="none" value={email} onChangeText={setEmail} />
        {mode === 'register' && (
          <>
            <Text style={styles.label}>Name</Text>
            <TextInput style={styles.input} value={name} onChangeText={setName} />
          </>
        )}
        <Text style={styles.label}>Password</Text>
        <TextInput style={styles.input} secureTextEntry value={password} onChangeText={setPassword} />
        {auth.error ? <Text style={styles.error}>{auth.error}</Text> : null}
        <TouchableOpacity style={styles.btn} onPress={submit} disabled={auth.loading}>
          {auth.loading ? <ActivityIndicator color="#fff" /> : <Text style={styles.btnText}>{mode === 'login' ? 'Sign in' : 'Create account'}</Text>}
        </TouchableOpacity>
        <TouchableOpacity onPress={() => setMode(mode === 'login' ? 'register' : 'login')}>
          <Text style={styles.link}>{mode === 'login' ? "Don't have an account? Sign up" : 'Have an account? Sign in'}</Text>
        </TouchableOpacity>
      </View>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  wrap: { flex: 1, justifyContent: 'center', padding: 24, backgroundColor: '#f7f8fa' },
  brand: { fontSize: 14, fontWeight: '600', color: '#555', textAlign: 'center', marginBottom: 6 },
  heading: { fontSize: 26, fontWeight: '700', color: '#111', textAlign: 'center', marginBottom: 18 },
  card: { backgroundColor: '#fff', borderRadius: 12, padding: 20 },
  label: { fontSize: 12, color: '#666', marginBottom: 4 },
  input: { borderWidth: 1, borderColor: '#ddd', borderRadius: 8, padding: 12, marginBottom: 14, fontSize: 15 },
  btn: { backgroundColor: '#111', borderRadius: 8, padding: 12, alignItems: 'center', marginTop: 4 },
  btnText: { color: '#fff', fontWeight: '600' },
  link: { marginTop: 14, textAlign: 'center', color: '#2563eb' },
  error: { color: '#b91c1c', marginBottom: 8 },
});
