import React, { useEffect, useState } from 'react';
import { Provider, useSelector } from 'react-redux';
import { NavigationContainer } from '@react-navigation/native';
import { createStackNavigator } from '@react-navigation/stack';
import { StatusBar } from 'expo-status-bar';

import { store } from './src/store';
import { setAuthBridge } from './src/services/api';
import { logout, hydrateFromSecureStore } from './src/store/authSlice';
import * as secure from './src/services/secureStorage';

import LoginScreen from './src/screens/LoginScreen';
import DashboardScreen from './src/screens/DashboardScreen';
import SendMoneyScreen from './src/screens/SendMoneyScreen';
import TransactionHistoryScreen from './src/screens/TransactionHistoryScreen';
import TransactionDetailScreen from './src/screens/TransactionDetailScreen';

const Stack = createStackNavigator();

setAuthBridge(
  async () => secure.getItem('wallet.token'),
  () => store.dispatch(logout())
);

function RootNavigator() {
  const token = useSelector((s) => s.auth.token);
  return (
    <Stack.Navigator
      screenOptions={{
        headerStyle: { backgroundColor: '#111' },
        headerTintColor: '#fff',
        headerTitleStyle: { fontWeight: '600' },
      }}>
      {token ? (
        <>
          <Stack.Screen name="Dashboard" component={DashboardScreen} />
          <Stack.Screen name="Send" component={SendMoneyScreen} />
          <Stack.Screen name="History" component={TransactionHistoryScreen} options={{ title: 'Transactions' }} />
          <Stack.Screen name="TransactionDetail" component={TransactionDetailScreen} options={{ title: 'Detail' }} />
        </>
      ) : (
        <Stack.Screen name="Login" component={LoginScreen} options={{ headerShown: false }} />
      )}
    </Stack.Navigator>
  );
}

function Boot() {
  const [ready, setReady] = useState(false);
  useEffect(() => {
    (async () => {
      await store.dispatch(hydrateFromSecureStore());
      setReady(true);
    })();
  }, []);
  if (!ready) return null;
  return (
    <NavigationContainer>
      <StatusBar style="light" />
      <RootNavigator />
    </NavigationContainer>
  );
}

export default function App() {
  return (
    <Provider store={store}>
      <Boot />
    </Provider>
  );
}
