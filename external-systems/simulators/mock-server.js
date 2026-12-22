// Mock API server using json-server
// Serves ERP, Tax, Clock, Payment, Carrier and Email APIs under namespaced paths
const fs = require('fs');
const path = require('path');
const jsonServer = require('json-server');

const server = jsonServer.create();
const middlewares = jsonServer.defaults({
  logger: true,
  noCors: false
});

server.use(middlewares);
server.use(jsonServer.bodyParser);

// ERP subsystem health check
server.get('/erp/health', (req, res) => {
  res.status(200).json({
    status: 'UP',
    subsystem: 'ERP',
    timestamp: new Date().toISOString()
  });
});

// Tax subsystem health check
server.get('/tax/health', (req, res) => {
  res.status(200).json({
    status: 'UP',
    subsystem: 'Tax',
    timestamp: new Date().toISOString()
  });
});

// Clock subsystem health check
server.get('/clock/health', (req, res) => {
  res.status(200).json({
    status: 'UP',
    subsystem: 'Clock',
    timestamp: new Date().toISOString()
  });
});

// Payment subsystem health check
server.get('/payment/health', (req, res) => {
  res.status(200).json({
    status: 'UP',
    subsystem: 'Payment',
    timestamp: new Date().toISOString()
  });
});

// Carrier subsystem health check
server.get('/carrier/health', (req, res) => {
  res.status(200).json({
    status: 'UP',
    subsystem: 'Carrier',
    timestamp: new Date().toISOString()
  });
});

// Email subsystem health check
server.get('/email/health', (req, res) => {
  res.status(200).json({
    status: 'UP',
    subsystem: 'Email',
    timestamp: new Date().toISOString()
  });
});

// ERP product photos (external-systems/erp-images). In the container they are copied to
// ./erp-images; when run from a checkout they are read from the sibling folder.
const erpImagesDir = (process.env.ERP_IMAGES_DIR && path.resolve(process.env.ERP_IMAGES_DIR))
  || [path.join(__dirname, 'erp-images'), path.join(__dirname, '..', 'erp-images')].find((dir) => fs.existsSync(dir));

server.get('/erp/images/:file', (req, res) => {
  const { file } = req.params;
  if (!erpImagesDir || !/^[A-Za-z0-9-]+\.jpg$/.test(file)) {
    return res.status(404).json({ error: 'Image not found' });
  }
  res.sendFile(path.join(erpImagesDir, file), { headers: { 'Content-Type': 'image/jpeg' } }, (err) => {
    if (err && !res.headersSent) {
      res.status(404).json({ error: 'Image not found' });
    }
  });
});

// In-memory data for ERP API
const erpRouter = jsonServer.router({
  products: [
    {
      id: "HP-15",
      title: "HP Laptop 15",
      description: "15.6-inch laptop with Intel Core i5 processor",
      price: 699.99,
      category: "Laptops",
      brand: "HP",
      imageUrl: "/erp/images/HP-15.jpg",
      availableQuantity: 100
    },
    {
      id: "DELL-XPS",
      title: "Dell XPS 13",
      description: "13.3-inch ultrabook with Intel Core i7 processor",
      price: 1299.99,
      category: "Laptops",
      brand: "Dell",
      imageUrl: "/erp/images/DELL-XPS.jpg",
      availableQuantity: 100
    },
    {
      id: "LENOVO-T14",
      title: "Lenovo ThinkPad T14",
      description: "14-inch business laptop",
      price: 999.99,
      category: "Laptops",
      brand: "Lenovo",
      imageUrl: "/erp/images/LENOVO-T14.jpg",
      availableQuantity: 100
    },
    {
      id: "ASUS-ZENBOOK-14",
      title: "ASUS Zenbook 14",
      description: "14-inch OLED ultrabook with Intel Core Ultra 7 processor",
      price: 899.99,
      category: "Laptops",
      brand: "ASUS",
      imageUrl: "/erp/images/ASUS-ZENBOOK-14.jpg",
      availableQuantity: 100
    },
    {
      id: "DELL-U2723QE",
      title: "Dell UltraSharp 27 4K",
      description: "27-inch 4K IPS monitor with USB-C hub",
      price: 579.99,
      category: "Monitors",
      brand: "Dell",
      imageUrl: "/erp/images/DELL-U2723QE.jpg",
      availableQuantity: 100
    },
    {
      id: "LG-27UL500",
      title: "LG 27-inch 4K UHD Monitor",
      description: "27-inch 4K UHD IPS monitor with HDR10",
      price: 299.99,
      category: "Monitors",
      brand: "LG",
      imageUrl: "/erp/images/LG-27UL500.jpg",
      availableQuantity: 100
    },
    {
      id: "SAMSUNG-S24",
      title: "Samsung 24-inch FHD Monitor",
      description: "24-inch Full HD monitor with slim bezels",
      price: 149.99,
      category: "Monitors",
      brand: "Samsung",
      imageUrl: "/erp/images/SAMSUNG-S24.jpg",
      availableQuantity: 100
    },
    {
      id: "LOGI-MX3S",
      title: "Logitech MX Master 3S",
      description: "Wireless performance mouse with quiet clicks",
      price: 99.99,
      category: "Accessories",
      brand: "Logitech",
      imageUrl: "/erp/images/LOGI-MX3S.jpg",
      availableQuantity: 100
    },
    {
      id: "LOGI-MXKEYS",
      title: "Logitech MX Keys",
      description: "Wireless illuminated keyboard for Mac and PC",
      price: 109.99,
      category: "Accessories",
      brand: "Logitech",
      imageUrl: "/erp/images/LOGI-MXKEYS.jpg",
      availableQuantity: 100
    },
    {
      id: "ANKER-HUB-7",
      title: "Anker 7-in-1 USB-C Hub",
      description: "USB-C hub with HDMI, USB-A, SD card reader and power delivery",
      price: 39.99,
      category: "Accessories",
      brand: "Anker",
      imageUrl: "/erp/images/ANKER-HUB-7.jpg",
      availableQuantity: 100
    }
  ]
});

// Stock a newly created product gets. Available quantity reflects the ERP's own stock, so it is read-only for
// clients: whatever a create request sends is replaced with this.
const NEW_PRODUCT_AVAILABLE_QUANTITY = 100;

// Coerce string prices to numbers on product creation, and give the product its stock level
server.post('/erp/api/products', (req, res, next) => {
  if (req.body && typeof req.body.price === 'string') {
    req.body.price = parseFloat(req.body.price);
  }
  if (req.body) {
    req.body.availableQuantity = NEW_PRODUCT_AVAILABLE_QUANTITY;
  }
  next();
});

// Promotion endpoint - returns default no-promotion state
server.get('/erp/api/promotion', (req, res) => {
  res.status(200).json({
    promotionActive: false,
    discount: 1.0
  });
});

server.get('/erp/api', (req, res) => {
  res.status(200).json({
    message: 'ERP API',
    endpoints: ['/erp/api/products', '/erp/api/promotion']
  });
});
server.use('/erp/api', erpRouter);

// In-memory data for Tax API
const taxRouter = jsonServer.router({
  countries: [
    {
      id: "US",
      countryName: "United States",
      taxRate: 0.07
    },
    {
      id: "GB",
      countryName: "United Kingdom",
      taxRate: 0.2
    },
    {
      id: "DE",
      countryName: "Germany",
      taxRate: 0.19
    },
    {
      id: "FR",
      countryName: "France",
      taxRate: 0.2
    },
    {
      id: "JP",
      countryName: "Japan",
      taxRate: 0.1
    }
  ]
});

server.get('/tax/api', (req, res) => {
  res.status(200).json({
    message: 'Tax API',
    endpoints: ['/tax/api/countries']
  });
});
server.use('/tax/api', taxRouter);

// Clock API - returns fixed timestamp
server.get('/clock/api/time', (req, res) => {
  res.status(200).json({
    time: '2024-01-15T10:30:00.000Z'
  });
});

// Payment API - takes a payment. The paymentToken picks the outcome, so a test can ask for each one:
//   tok_declined     -> 200 with status DECLINED (a business outcome, not a transport error)
//   tok_unavailable  -> 503, the provider is down
//   anything else    -> 200 with status APPROVED and a payment reference
let paymentSequence = 0;
server.get('/payment/api', (req, res) => {
  res.status(200).json({
    message: 'Payment API',
    endpoints: ['/payment/api/payments']
  });
});
server.post('/payment/api/payments', (req, res) => {
  const { amount, paymentToken } = req.body || {};
  if (paymentToken === 'tok_unavailable') {
    return res.status(503).json({ message: 'Payment provider is temporarily unavailable' });
  }
  if (typeof amount !== 'number' || !(amount > 0)) {
    return res.status(400).json({ message: 'amount must be a positive number' });
  }
  if (paymentToken === 'tok_declined') {
    return res.status(200).json({ status: 'DECLINED', paymentReference: null, amount, reason: 'Card declined' });
  }
  paymentSequence += 1;
  res.status(200).json({
    status: 'APPROVED',
    paymentReference: `PAY-${String(paymentSequence).padStart(6, '0')}`,
    amount,
    reason: null
  });
});

// Carrier API - creates a shipment and reports its tracking. A new shipment is IN_TRANSIT until the
// simulator is told it was delivered (POST /carrier/api/shipments/:trackingNumber/deliver, a simulator-only control).
// A create request may carry an Idempotency-Key header: while that key's shipment is not cancelled, repeating the
// request returns it instead of booking another. POST /carrier/api/shipments/:trackingNumber/cancel cancels one.
const shipments = new Map();
const shipmentsByIdempotencyKey = new Map();
let shipmentSequence = 0;
server.get('/carrier/api', (req, res) => {
  res.status(200).json({
    message: 'Carrier API',
    endpoints: ['/carrier/api/shipments', '/carrier/api/shipments/:trackingNumber', '/carrier/api/shipments/:trackingNumber/cancel']
  });
});
server.post('/carrier/api/shipments', (req, res) => {
  const { orderNumber } = req.body || {};
  if (typeof orderNumber !== 'string' || orderNumber.trim() === '') {
    return res.status(400).json({ message: 'orderNumber is required' });
  }
  const idempotencyKey = req.get('Idempotency-Key');
  const booked = idempotencyKey && shipmentsByIdempotencyKey.get(idempotencyKey);
  // A cancelled shipment frees its key, so the order can be shipped again.
  if (booked && booked.status !== 'CANCELLED') {
    if (booked.orderNumber !== orderNumber) {
      return res.status(422).json({ message: 'Idempotency-Key was already used for another order' });
    }
    return res.status(201).json(booked);
  }
  shipmentSequence += 1;
  const shipment = {
    trackingNumber: `TRK-${String(shipmentSequence).padStart(6, '0')}`,
    orderNumber,
    status: 'IN_TRANSIT'
  };
  shipments.set(shipment.trackingNumber, shipment);
  if (idempotencyKey) {
    shipmentsByIdempotencyKey.set(idempotencyKey, shipment);
  }
  res.status(201).json(shipment);
});
server.get('/carrier/api/shipments/:trackingNumber', (req, res) => {
  const shipment = shipments.get(req.params.trackingNumber);
  if (!shipment) {
    return res.status(404).json({ message: 'Shipment not found' });
  }
  res.status(200).json(shipment);
});
server.post('/carrier/api/shipments/:trackingNumber/deliver', (req, res) => {
  const shipment = shipments.get(req.params.trackingNumber);
  if (!shipment) {
    return res.status(404).json({ message: 'Shipment not found' });
  }
  if (shipment.status === 'CANCELLED') {
    return res.status(409).json({ message: 'Shipment is cancelled' });
  }
  shipment.status = 'DELIVERED';
  res.status(200).json(shipment);
});
server.post('/carrier/api/shipments/:trackingNumber/cancel', (req, res) => {
  const shipment = shipments.get(req.params.trackingNumber);
  if (!shipment) {
    return res.status(404).json({ message: 'Shipment not found' });
  }
  if (shipment.status === 'DELIVERED') {
    return res.status(409).json({ message: 'Shipment is already delivered' });
  }
  shipment.status = 'CANCELLED';
  res.status(200).json(shipment);
});

// Email API - accepts a message to send and records it for lookup. Email is outbound only: the shop
// sends, nothing is read back except to check what was sent. The recipient picks the outcome:
//   unavailable@example.com -> 503, the email service is down
//   anything else           -> 202 with the recorded message (status SENT)
const emails = new Map();
let emailSequence = 0;
server.get('/email/api', (req, res) => {
  res.status(200).json({
    message: 'Email API',
    endpoints: ['/email/api/emails', '/email/api/emails/:id']
  });
});
server.post('/email/api/emails', (req, res) => {
  const { to, type, orderNumber } = req.body || {};
  if (to === 'unavailable@example.com') {
    return res.status(503).json({ message: 'Email service is temporarily unavailable' });
  }
  if (typeof to !== 'string' || to.trim() === '') {
    return res.status(400).json({ message: 'to is required' });
  }
  if (!['ORDER_PLACED', 'ORDER_CANCELLED', 'ORDER_DELIVERED'].includes(type)) {
    return res.status(400).json({ message: 'type must be ORDER_PLACED, ORDER_CANCELLED or ORDER_DELIVERED' });
  }
  emailSequence += 1;
  const email = {
    id: `EML-${String(emailSequence).padStart(6, '0')}`,
    to,
    type,
    orderNumber: orderNumber || null,
    status: 'SENT'
  };
  emails.set(email.id, email);
  res.status(202).json(email);
});
server.get('/email/api/emails/:id', (req, res) => {
  const email = emails.get(req.params.id);
  if (!email) {
    return res.status(404).json({ message: 'Email not found' });
  }
  res.status(200).json(email);
});

const port = 9000;
server.listen(port, () => {
  console.log(`Mock API Server running on http://localhost:${port}`);
  console.log(`ERP Health: http://localhost:${port}/erp/health`);
  console.log(`ERP API: http://localhost:${port}/erp/api/products`);
  console.log(`Tax Health: http://localhost:${port}/tax/health`);
  console.log(`Tax API: http://localhost:${port}/tax/api/countries`);
  console.log(`Clock Health: http://localhost:${port}/clock/health`);
  console.log(`Clock API: http://localhost:${port}/clock/api/time`);
  console.log(`Payment Health: http://localhost:${port}/payment/health`);
  console.log(`Payment API: http://localhost:${port}/payment/api/payments`);
  console.log(`Carrier Health: http://localhost:${port}/carrier/health`);
  console.log(`Carrier API: http://localhost:${port}/carrier/api/shipments`);
  console.log(`Email Health: http://localhost:${port}/email/health`);
  console.log(`Email API: http://localhost:${port}/email/api/emails`);
});
